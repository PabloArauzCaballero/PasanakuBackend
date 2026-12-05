package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.AutoresPublicos;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Cursor;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Pagina;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.RechazosDeLaBase;
import bo.aportaya.publicidad.dominio.CalificacionAgregada;
import bo.aportaya.publicidad.dominio.FiltroDeTexto;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio.Ambito;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio.Denuncia;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio.NuevaResena;
import bo.aportaya.publicidad.infraestructura.ResenaDeCompraRepositorio.Resena;
import bo.aportaya.publicidad.infraestructura.SugerenciaAlSocioRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-141 · Calificar y resenar una compra (MKT Ola 1, decision D8): califica quien recibio la compra, una vez; el socio
 * responde una vez; cualquier otra persona denuncia una vez. Organismo con la transaccion; la elegibilidad la decide la
 * ESCRITURA ({@link ResenaDeCompraRepositorio}) y la vuelve a exigir la base (R-PUB-10).
 *
 * <p><b>Idempotencia.</b> La clave de la resena se guarda ({@code clave_idempotencia} UNIQUE). La denuncia no tiene
 * columna de clave: su id se DERIVA de la clave, asi que repetirla devuelve la misma denuncia. La respuesta tampoco: se
 * reconoce por su contenido (mismo representante, mismo texto). Las dos son brechas del esquema registradas en el
 * reporte del lote L2. El texto original nunca se loguea ni se guarda: solo el filtrado (regla 90.2.1).
 */
@Service
public class CU141CalificarCompra {

    private final Datos datos;
    private final ResenaDeCompraRepositorio resenas;
    private final SugerenciaAlSocioRepositorio sugerencias;
    private final CompraAAliadoRepositorio compras;
    private final TransactionTemplate escritura;
    private final TransactionTemplate lectura;
    private final Reloj reloj;
    private final AutoresPublicos autores;

    /** Sin contrato con identidad todavia (brecha AMB-L2-1): el autor se muestra como «Comprador verificado». */
    @Autowired
    public CU141CalificarCompra(
            Datos datos,
            ResenaDeCompraRepositorio resenas,
            SugerenciaAlSocioRepositorio sugerencias,
            CompraAAliadoRepositorio compras,
            PlatformTransactionManager transacciones,
            Reloj reloj) {
        this(datos, resenas, sugerencias, compras, transacciones, reloj, CU142SugerirAlSocio.NombreDelAutor.SIN_NOMBRE);
    }

    public CU141CalificarCompra(
            Datos datos,
            ResenaDeCompraRepositorio resenas,
            SugerenciaAlSocioRepositorio sugerencias,
            CompraAAliadoRepositorio compras,
            PlatformTransactionManager transacciones,
            Reloj reloj,
            CU142SugerirAlSocio.NombreDelAutor nombres) {
        this.datos = datos;
        this.resenas = resenas;
        this.sugerencias = sugerencias;
        this.compras = compras;
        this.escritura = new TransactionTemplate(transacciones);
        this.lectura = ConsultarMisCompras.soloLectura(transacciones);
        this.reloj = reloj;
        this.autores = new AutoresPublicos(nombres);
    }

    // ------------------------------------------------------------------ calificar

    public ResenaVista calificar(UUID compraId, String clave, EntradaResena e, ContextoSesion ctx) {
        Resena r = escribir(ctx, dsl -> {
            Optional<Resena> previa = resenas.porClave(dsl, clave);
            if (previa.isPresent()) {
                return mismaCalificacion(previa.get(), compraId, ctx);
            }
            exigirClaveLibre(dsl, clave);
            var compra = compras.ver(dsl, compraId)
                    .filter(c -> c.compradaPor().equals(ctx.usuarioId()))
                    .orElseThrow(NoEncontrado::new);
            Optional<FiltroDeTexto.Resultado> texto = ConsultarMisCompras.publicableOpcional(e.texto());
            var nueva = new NuevaResena(
                    UUID.randomUUID(),
                    compraId,
                    ctx.usuarioId(),
                    e.estrellasProducto(),
                    e.estrellasSocio(),
                    texto.map(FiltroDeTexto.Resultado::texto).orElse(null),
                    texto.map(FiltroDeTexto.Resultado::filtrado).orElse(false),
                    clave,
                    ahora());
            if (resenas.insertarSiCalifica(dsl, nueva)) {
                return resenas.ver(dsl, nueva.id()).orElseThrow();
            }
            if (!ConsultarMisCompras.ENTREGADAS.contains(compra.estado())) {
                throw new Conflicto(
                        CodigoError.de(141, 1), "Esta compra todavia no se entrego: no se puede calificar.");
            }
            // Cero filas con la compra entregada: ya tiene resena, o un envio simultaneo con ESTA clave gano.
            return resenas.porClave(dsl, clave)
                    .map(otra -> mismaCalificacion(otra, compraId, ctx))
                    .orElseThrow(CU141CalificarCompra::yaCalificada);
        });
        return autores.vista(r);
    }

    private static Resena mismaCalificacion(Resena r, UUID compraId, ContextoSesion ctx) {
        if (!r.compraId().equals(compraId) || !r.escritaPor().equals(ctx.usuarioId())) {
            throw otraOperacion();
        }
        return r;
    }

    // ------------------------------------------------------------------ responder

    public ResenaVista responder(UUID resenaId, String clave, String texto, ContextoSesion ctx) {
        Resena r = escribir(ctx, dsl -> {
            exigirClaveLibre(dsl, clave);
            if (resenas.porClave(dsl, clave).isPresent()) {
                throw otraOperacion();
            }
            Resena resena = resenas.ver(dsl, resenaId)
                    .filter(x -> compras.representa(dsl, ctx.usuarioId(), x.socioId()))
                    .orElseThrow(NoEncontrado::new);
            String filtrado = ConsultarMisCompras.publicable(texto, 141).texto();
            if (resenas.responder(dsl, resenaId, filtrado, ctx.usuarioId(), ahora())) {
                return resenas.ver(dsl, resenaId).orElseThrow();
            }
            boolean mismaRespuesta =
                    resena.respondidaPor().filter(ctx.usuarioId()::equals).isPresent()
                            && resena.respuestaSocio().filter(filtrado::equals).isPresent();
            if (!mismaRespuesta) {
                throw new Conflicto(CodigoError.de(141, 4), "Esta resena ya tiene respuesta del socio.");
            }
            return resena;
        });
        return autores.vista(r);
    }

    // ------------------------------------------------------------------ denunciar

    public DenunciaVista denunciar(UUID resenaId, String clave, String motivo, String detalle, ContextoSesion ctx) {
        UUID denunciaId = denunciaDe(clave);
        Denuncia d = escribir(ctx, dsl -> {
            Optional<Denuncia> previa = resenas.denuncia(dsl, denunciaId);
            if (previa.isPresent()) {
                if (!previa.get().resenaId().equals(resenaId)
                        || !previa.get().denunciadaPor().equals(ctx.usuarioId())) {
                    throw otraOperacion();
                }
                return previa.get();
            }
            if (resenas.porClave(dsl, clave).isPresent()
                    || sugerencias.porClave(dsl, clave).isPresent()) {
                throw otraOperacion();
            }
            Resena resena = resenas.ver(dsl, resenaId).orElseThrow(NoEncontrado::new);
            if (resenas.denunciaDe(dsl, resenaId, ctx.usuarioId()).isPresent()) {
                throw yaDenunciada();
            }
            if (!"PUBLICADA".equals(resena.estado())) {
                throw new NoEncontrado();
            }
            if (resena.escritaPor().equals(ctx.usuarioId())) {
                throw new ErrorDeNegocio(CodigoError.de(141, 7), "No podes denunciar tu propia resena.");
            }
            String limpio = ConsultarMisCompras.publicableOpcional(detalle)
                    .filter(f -> !f.vacio())
                    .map(FiltroDeTexto.Resultado::texto)
                    .orElse(null);
            var nueva = new Denuncia(denunciaId, resenaId, ctx.usuarioId(), motivo, limpio, "ABIERTA");
            if (!resenas.denunciar(dsl, nueva, ahora())) {
                throw yaDenunciada();
            }
            resenas.pasarARevision(dsl, resenaId, ahora());
            return nueva;
        });
        return new DenunciaVista(d.id(), d.resenaId(), d.estado());
    }

    // ------------------------------------------------------------------ listar

    public ResenasConResumen deLaPublicacion(UUID publicacionId, Integer limite, String cursor, ContextoSesion ctx) {
        Function<DSLContext, Boolean> aLaVenta =
                dsl -> compras.ofertaALaVenta(dsl, publicacionId, ahora()).isPresent();
        return listar(Ambito.PUBLICACION, publicacionId, limite, cursor, ctx, aLaVenta);
    }

    public ResenasConResumen delSocio(UUID socioId, Integer limite, String cursor, ContextoSesion ctx) {
        Function<DSLContext, Boolean> activo = dsl -> sugerencias.socioActivo(dsl, socioId);
        return listar(Ambito.SOCIO, socioId, limite, cursor, ctx, activo);
    }

    private ResenasConResumen listar(
            Ambito ambito,
            UUID id,
            Integer limite,
            String cursor,
            ContextoSesion ctx,
            Function<DSLContext, Boolean> visible) {
        String lista = ambito == Ambito.PUBLICACION ? Cursor.RESENAS_PUBLICACION : Cursor.RESENAS_SOCIO;
        int n = ConsultarMisCompras.tamano(limite);
        var desde = Cursor.leer(lista, cursor);
        return ConsultarMisCompras.enLectura(lectura, datos, ctx, dsl -> {
            if (!visible.apply(dsl)) {
                throw new NoEncontrado();
            }
            var filas = resenas.publicadas(dsl, ambito, id, desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1);
            var pagina = Pagina.de(filas, n, r -> new Cursor(lista, r.creadaEn(), r.id()))
                    .mapear(autores::vista);
            return new ResenasConResumen(pagina, resenas.agregado(dsl, ambito, id));
        });
    }

    /** La clave no puede ser la de una sugerencia ni la de una denuncia. */
    private void exigirClaveLibre(DSLContext dsl, String clave) {
        if (sugerencias.porClave(dsl, clave).isPresent()
                || resenas.denuncia(dsl, denunciaDe(clave)).isPresent()) {
            throw otraOperacion();
        }
    }

    /** El id de la denuncia nace de la clave: repetirla da la misma denuncia (la tabla no tiene columna de clave). */
    public static UUID denunciaDe(String clave) {
        return UUID.nameUUIDFromBytes(("denuncia:" + clave).getBytes(StandardCharsets.UTF_8));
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
        return new ErrorDeNegocio(CodigoError.de(141, 6), "Esa clave ya identifica otra operacion.");
    }

    static Conflicto yaCalificada() {
        return new Conflicto(CodigoError.de(141, 2), "Esta compra ya tiene su resena.");
    }

    static Conflicto yaDenunciada() {
        return new Conflicto(CodigoError.de(141, 5), "Ya denunciaste esta resena.");
    }

    public record EntradaResena(int estrellasProducto, int estrellasSocio, String texto) {}

    public record ResenaVista(
            UUID resenaId,
            UUID publicacionId,
            UUID socioId,
            String autor,
            int estrellasProducto,
            int estrellasSocio,
            Optional<String> texto,
            boolean textoFiltrado,
            String estado,
            Optional<String> respuestaSocio,
            Optional<OffsetDateTime> respondidaEn,
            OffsetDateTime creadaEn) {}

    public record ResenasConResumen(Pagina<ResenaVista> pagina, CalificacionAgregada resumen) {}

    public record DenunciaVista(UUID denunciaId, UUID resenaId, String estado) {}
}
