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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-142 · Sugerir al socio (MKT Ola 1, decision D1): el cliente que RECIBIO una compra de ese socio le sugiere algo
 * con 1 a 5 estrellas; no se publica en la tienda. La compra que la habilita la elige la escritura (la entregada mas
 * reciente de la persona con ese socio) y la vuelve a exigir la base (R-PUB-11). Solo un representante ACTIVO del
 * socio lista las del socio; la primera vez que las ve pasan a LEIDA con la precondicion en el UPDATE.
 */
@Service
public class CU142SugerirAlSocio {

    private final Datos datos;
    private final SugerenciaAlSocioRepositorio sugerencias;
    private final ResenaDeCompraRepositorio resenas;
    private final CompraAAliadoRepositorio compras;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final Reloj reloj;
    private final AutoresPublicos autores;

    /** Sin contrato con identidad todavia (brecha AMB-L2-1): el autor se muestra como «Comprador verificado». */
    @Autowired
    public CU142SugerirAlSocio(
            Datos datos,
            SugerenciaAlSocioRepositorio sugerencias,
            ResenaDeCompraRepositorio resenas,
            CompraAAliadoRepositorio compras,
            PlatformTransactionManager transacciones,
            Reloj reloj) {
        this(datos, sugerencias, resenas, compras, transacciones, reloj, NombreDelAutor.SIN_NOMBRE);
    }

    public CU142SugerirAlSocio(
            Datos datos,
            SugerenciaAlSocioRepositorio sugerencias,
            ResenaDeCompraRepositorio resenas,
            CompraAAliadoRepositorio compras,
            PlatformTransactionManager transacciones,
            Reloj reloj,
            NombreDelAutor nombres) {
        this.datos = datos;
        this.sugerencias = sugerencias;
        this.resenas = resenas;
        this.compras = compras;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = ConsultarMisCompras.soloLectura(transacciones);
        this.reloj = reloj;
        this.autores = new AutoresPublicos(nombres);
    }

    public SugerenciaVista sugerir(UUID socioId, String clave, EntradaSugerencia e, ContextoSesion ctx) {
        Sugerencia s = escribir(ctx, dsl -> {
            Optional<Sugerencia> previa = sugerencias.porClave(dsl, clave);
            if (previa.isPresent()) {
                return mismaSugerencia(previa.get(), socioId, ctx);
            }
            if (resenas.porClave(dsl, clave).isPresent()
                    || resenas.denuncia(dsl, CU141CalificarCompra.denunciaDe(clave))
                            .isPresent()) {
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
        return autores.vista(s);
    }

    /** Las del socio, solo para sus representantes ACTIVOS; las que se ven por primera vez pasan a LEIDA. */
    public Pagina<SugerenciaVista> delSocio(UUID socioId, Integer limite, String cursor, ContextoSesion ctx) {
        int n = ConsultarMisCompras.tamano(limite);
        var desde = Cursor.leer(Cursor.SUGERENCIAS_SOCIO, cursor);
        return escribir(ctx, dsl -> {
            if (!sugerencias.socioActivo(dsl, socioId) || !compras.representa(dsl, ctx.usuarioId(), socioId)) {
                throw new NoEncontrado();
            }
            var filas = sugerencias.delSocio(dsl, socioId, desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1);
            var pagina = Pagina.de(filas, n, s -> new Cursor(Cursor.SUGERENCIAS_SOCIO, s.creadaEn(), s.id()));
            var leidas = new HashSet<>(sugerencias.marcarLeidas(
                    dsl, pagina.items().stream().map(Sugerencia::id).toList()));
            return pagina.mapear(s -> autores.vista(leidas.contains(s.id()) ? leida(s) : s));
        });
    }

    public Pagina<SugerenciaVista> mias(Integer limite, String cursor, ContextoSesion ctx) {
        int n = ConsultarMisCompras.tamano(limite);
        var desde = Cursor.leer(Cursor.MIS_SUGERENCIAS, cursor);
        return ConsultarMisCompras.enLectura(lectura, datos, ctx, dsl -> Pagina.de(
                        sugerencias.deLaPersona(
                                dsl, ctx.usuarioId(), desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1),
                        n,
                        s -> new Cursor(Cursor.MIS_SUGERENCIAS, s.creadaEn(), s.id()))
                .mapear(autores::vista));
    }

    private static Sugerencia mismaSugerencia(Sugerencia s, UUID socioId, ContextoSesion ctx) {
        if (!s.socioId().equals(socioId) || !s.sugeridaPor().equals(ctx.usuarioId())) {
            throw otraOperacion();
        }
        return s;
    }

    private static Sugerencia leida(Sugerencia s) {
        return new Sugerencia(
                s.id(),
                s.socioId(),
                s.compraId(),
                s.sugeridaPor(),
                s.tipo(),
                s.estrellas(),
                s.texto(),
                s.textoFiltrado(),
                "LEIDA",
                s.clave(),
                s.creadaEn());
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
     * El puerto del nombre de una persona (brecha AMB-L2-1): el nombre vive en {@code identidad} y publicidad no puede
     * leer esa base (regla 98.1.1). Hasta que haya contrato, produccion usa {@link #SIN_NOMBRE}; las pruebas usan un
     * DOBLE declarado en tres niveles (correcto, limite, invalido).
     */
    @FunctionalInterface
    public interface NombreDelAutor {

        NombreDelAutor SIN_NOMBRE = usuarioId -> Optional.empty();

        Optional<NombreDePersona> de(UUID usuarioId);
    }

    public record NombreDePersona(String nombres, String apellidos) {}

    /** Como se muestra quien escribio: nombre de pila e inicial del apellido; nunca el id ni el contacto. */
    public static final class AutoresPublicos {

        public static final String SIN_NOMBRE_PUBLICO = "Comprador verificado";

        private final NombreDelAutor nombres;

        AutoresPublicos(NombreDelAutor nombres) {
            this.nombres = nombres;
        }

        /** Si el puerto falla o no sabe el nombre, el autor queda anonimo: la resena no deja de mostrarse. */
        String de(UUID usuarioId) {
            try {
                return publico(nombres.de(usuarioId));
            } catch (RuntimeException e) {
                return SIN_NOMBRE_PUBLICO;
            }
        }

        public static String publico(Optional<NombreDePersona> nombre) {
            if (nombre.isEmpty()
                    || nombre.get().nombres() == null
                    || nombre.get().nombres().isBlank()) {
                return SIN_NOMBRE_PUBLICO;
            }
            String pila = nombre.get().nombres().strip().split("\\s+")[0];
            String apellidos = nombre.get().apellidos() == null
                    ? ""
                    : nombre.get().apellidos().strip();
            if (apellidos.isEmpty()) {
                return pila;
            }
            return pila + " " + new String(Character.toChars(Character.toUpperCase(apellidos.codePointAt(0)))) + ".";
        }

        ResenaVista vista(Resena r) {
            return new ResenaVista(
                    r.id(),
                    r.publicacionId(),
                    r.socioId(),
                    de(r.escritaPor()),
                    r.estrellasProducto(),
                    r.estrellasSocio(),
                    r.texto(),
                    r.textoFiltrado(),
                    r.estado(),
                    r.respuestaSocio(),
                    r.respondidaEn(),
                    r.creadaEn());
        }

        SugerenciaVista vista(Sugerencia s) {
            return new SugerenciaVista(
                    s.id(),
                    s.socioId(),
                    de(s.sugeridaPor()),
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
