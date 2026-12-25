package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Cursor;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Pagina;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.RechazosDeLaBase;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio.Resena;
import bo.aportaya.publicidad.infraestructura.SugerenciaAlSocioRepositorio;
import bo.aportaya.publicidad.infraestructura.SugerenciaAlSocioRepositorio.NuevaSugerencia;
import bo.aportaya.publicidad.infraestructura.SugerenciaAlSocioRepositorio.Sugerencia;
import bo.aportaya.publicidad.socios.aplicacion.RolesDelSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-142 · Sugerir al socio (MKT Ola 1, decision D1): el cliente que RECIBIO una compra de ese socio le sugiere algo
 * con 1 a 5 estrellas; no se publica en la tienda. La compra que la habilita la elige la escritura (la entregada mas
 * reciente de la persona con ese socio) y la vuelve a exigir la base (R-PUB-11). Solo un representante ACTIVO del
 * socio lista las del socio (lectura sin efecto, contrato 1.4.0) y las marca LEIDA con {@link #marcarLeidas}, con la
 * precondicion en el UPDATE.
 */
@Service
public class CU142SugerirAlSocio {

    private final Datos datos;
    private final SugerenciaAlSocioRepositorio sugerencias;
    private final ResenaDeCompraRepositorio resenas;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final CompraAAliadoRepositorio compras;
    private final RolesDelSocio roles;
    private final Reloj reloj;

    public CU142SugerirAlSocio(
            Datos datos,
            SugerenciaAlSocioRepositorio sugerencias,
            ResenaDeCompraRepositorio resenas,
            CompraAAliadoRepositorio compras,
            PlatformTransactionManager transacciones,
            RolesDelSocio roles,
            Reloj reloj) {
        this.datos = datos;
        this.sugerencias = sugerencias;
        this.resenas = resenas;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = ConsultarMisCompras.soloLectura(transacciones);
        this.compras = compras;
        this.roles = roles;
        this.reloj = reloj;
    }

    public SugerenciaVista sugerir(UUID socioId, String clave, EntradaSugerencia e, ContextoSesion ctx) {
        Sugerencia s = escribir(ctx, dsl -> {
            Optional<Sugerencia> previa = sugerencias.porClave(dsl, clave);
            if (previa.isPresent()) {
                return mismaSugerencia(previa.get(), socioId, ctx);
            }
            if (resenas.porClave(dsl, clave).isPresent()
                    || resenas.porClaveDeRespuesta(dsl, clave).isPresent()
                    || resenas.denunciaPorClave(dsl, clave).isPresent()) {
                throw otraOperacion();
            }
            if (!sugerencias.socioActivo(dsl, socioId)) {
                throw new NoEncontrado();
            }
            var texto = ConsultarMisCompras.publicable(e.texto(), 142);
            var nueva = new NuevaSugerencia(
                    UUID.randomUUID(),
                    socioId,
                    ctx.usuarioId(),
                    e.tipo(),
                    e.estrellas(),
                    texto.texto(),
                    texto.filtrado(),
                    clave,
                    ahora());
            if (sugerencias.insertarConLaUltimaCompra(dsl, nueva)) {
                return sugerencias.ver(dsl, nueva.id()).orElseThrow();
            }
            // Cero filas: no hay compra entregada, o un envio simultaneo con ESTA clave gano.
            return sugerencias
                    .porClave(dsl, clave)
                    .map(otra -> mismaSugerencia(otra, socioId, ctx))
                    .orElseThrow(() -> new Conflicto(
                            CodigoError.de(142, 1), "Todavia no recibiste ninguna compra de este socio."));
        });
        return AutoresPublicos.vista(s);
    }

    /** Las del socio, solo para sus representantes ACTIVOS. Lectura sin efecto (1.4.0): no cambia ningun estado. */
    public Pagina<SugerenciaVista> delSocio(UUID socioId, Integer limite, String cursor, ContextoSesion ctx) {
        int n = ConsultarMisCompras.tamano(limite);
        var desde = Cursor.leer(Cursor.SUGERENCIAS_SOCIO, cursor);
        return ConsultarMisCompras.enLectura(lectura, datos, ctx, dsl -> {
            exigir(dsl, socioId, ctx, PermisoDelSocio.SUGERENCIAS_VER);
            var filas = sugerencias.delSocio(dsl, socioId, desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1);
            return Pagina.de(filas, n, s -> new Cursor(Cursor.SUGERENCIAS_SOCIO, s.creadaEn(), s.id()))
                    .mapear(AutoresPublicos::vista);
        });
    }

    /**
     * {@code marcarSugerenciasLeidas} (1.4.0): RECIBIDA → LEIDA de las de la lista que son de ESE socio. Idempotente por
     * estado: repetir la misma lista devuelve 0. Un id ajeno o inexistente no cambia nada y no es error.
     */
    public int marcarLeidas(UUID socioId, List<UUID> ids, ContextoSesion ctx) {
        return escribir(ctx, dsl -> {
            exigir(dsl, socioId, ctx, PermisoDelSocio.SUGERENCIAS_GESTIONAR);
            return sugerencias.marcarLeidas(dsl, socioId, ids);
        });
    }

    private void exigir(DSLContext dsl, UUID socioId, ContextoSesion ctx, PermisoDelSocio permiso) {
        if (!sugerencias.socioActivo(dsl, socioId) || !compras.representa(dsl, ctx.usuarioId(), socioId)) {
            throw new NoEncontrado();
        }
        roles.exigirEnRutaPrevia(dsl, socioId, ctx, permiso, "AP-CU150-02");
    }

    public Pagina<SugerenciaVista> mias(Integer limite, String cursor, ContextoSesion ctx) {
        int n = ConsultarMisCompras.tamano(limite);
        var desde = Cursor.leer(Cursor.MIS_SUGERENCIAS, cursor);
        return ConsultarMisCompras.enLectura(lectura, datos, ctx, dsl -> Pagina.de(
                        sugerencias.deLaPersona(
                                dsl, ctx.usuarioId(), desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1),
                        n,
                        s -> new Cursor(Cursor.MIS_SUGERENCIAS, s.creadaEn(), s.id()))
                .mapear(AutoresPublicos::vista));
    }

    private static Sugerencia mismaSugerencia(Sugerencia s, UUID socioId, ContextoSesion ctx) {
        if (!s.socioId().equals(socioId) || !s.sugeridaPor().equals(ctx.usuarioId())) {
            throw otraOperacion();
        }
        return s;
    }

    private <T> T escribir(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        try {
            return escritura.execute(t -> datos.conContexto(ctx, trabajo));
        } catch (RuntimeException e) {
            throw RechazosDeLaBase.traducir(e);
        }
    }

    private OffsetDateTime ahora() {
        return OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
    }

    private static ErrorDeNegocio otraOperacion() {
        return new ErrorDeNegocio(CodigoError.de(142, 2), "Esa clave ya identifica otra operacion.");
    }

    /**
     * Como se muestra quien escribio (A10, contrato 1.4.0): siempre «Comprador verificado». No hay consentimiento
     * registrado para mostrar el nombre (regla 90.2.8), asi que no se pide ni se lee de ningun lado; tampoco el id ni
     * el contacto. Compartido por CU-141 (resenas) y CU-142 (sugerencias).
     */
    public static final class AutoresPublicos {

        public static final String COMPRADOR_VERIFICADO = "Comprador verificado";

        private AutoresPublicos() {}

        static ResenaVista vista(Resena r) {
            return new ResenaVista(
                    r.id(),
                    r.publicacionId(),
                    r.socioId(),
                    COMPRADOR_VERIFICADO,
                    r.estrellasProducto(),
                    r.estrellasSocio(),
                    r.texto(),
                    r.textoFiltrado(),
                    r.estado(),
                    r.respuestaSocio(),
                    r.respondidaEn(),
                    r.creadaEn());
        }

        static SugerenciaVista vista(Sugerencia s) {
            return new SugerenciaVista(
                    s.id(),
                    s.socioId(),
                    COMPRADOR_VERIFICADO,
                    s.tipo(),
                    s.estrellas(),
                    s.texto(),
                    s.textoFiltrado(),
                    s.estado(),
                    s.creadaEn());
        }
    }

    public record EntradaSugerencia(String tipo, int estrellas, String texto) {}

    public record SugerenciaVista(
            UUID sugerenciaId,
            UUID socioId,
            String autor,
            String tipo,
            int estrellas,
            String texto,
            boolean textoFiltrado,
            String estado,
            OffsetDateTime creadaEn) {}
}
