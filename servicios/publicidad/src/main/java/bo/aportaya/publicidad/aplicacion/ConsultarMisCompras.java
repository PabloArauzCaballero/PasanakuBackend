package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.dominio.FiltroDeTexto;
import bo.aportaya.publicidad.dominio.ReclamoDeCompra;
import bo.aportaya.publicidad.dominio.Sucursal;
import bo.aportaya.publicidad.infraestructura.MisComprasRepositorio;
import bo.aportaya.publicidad.infraestructura.MisComprasRepositorio.MiCompra;
import bo.aportaya.publicidad.infraestructura.SucursalesRepositorio;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * «Mis compras» (MKT Ola 1, CU-141, H1.S4.M6): las compras de quien tiene la sesion, con {@code puedeCalificar}.
 *
 * <p>{@code puedeCalificar} es un INDICIO para la app (entregada y sin resena): el servidor lo vuelve a verificar en la
 * escritura al calificar (R-PUB-10).
 *
 * <p>Tambien vive aca lo que comparten CU-141 y CU-142: el {@link Cursor} opaco de sus listados, el texto publicable,
 * los dos desenlaces que no son 422 ({@link NoEncontrado}, {@link Conflicto}) y la traduccion de lo que rechaza la
 * base. Viven anidados y no en archivos propios porque el lote L2 trabaja con una lista CERRADA de archivos (lotes
 * disjuntos, regla 70.4.9); separarlos es una mejora para cuando la Ola 1 este mergeada.
 */
@Service
public class ConsultarMisCompras {

    /** Tamano de pagina cuando el pedido no lo dice (el contrato lo acota a 1..50). */
    public static final int PAGINA_POR_DEFECTO = 20;

    static final Set<String> ENTREGADAS = Set.of("ENTREGA_CONFIRMADA", "PAGADA");

    private final Datos datos;
    private final MisComprasRepositorio compras;
    private final SucursalesRepositorio sucursales;
    private final TransactionTemplate lectura;

    public ConsultarMisCompras(
            Datos datos,
            MisComprasRepositorio compras,
            SucursalesRepositorio sucursales,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.compras = compras;
        this.sucursales = sucursales;
        this.lectura = soloLectura(transacciones);
    }

    public Pagina<CompraPropia> listar(Integer limite, String cursor, ContextoSesion ctx) {
        int n = tamano(limite);
        var desde = Cursor.leer(Cursor.MIS_COMPRAS, cursor);
        return enLectura(lectura, datos, ctx, dsl -> {
            var filas = compras.pagina(dsl, ctx.usuarioId(), desde.map(Cursor::fecha), desde.map(Cursor::id), n + 1);
            var pagina = Pagina.de(filas, n, c -> new Cursor(Cursor.MIS_COMPRAS, c.creadaEn(), c.id()));
            var locales = sucursales.porIds(
                    dsl,
                    pagina.items().stream()
                            .flatMap(c -> c.sucursalId().stream())
                            .collect(Collectors.toSet()));
            return pagina.mapear(c -> propia(c, c.sucursalId().map(locales::get)));
        });
    }

    private static CompraPropia propia(MiCompra c, Optional<Sucursal> sucursal) {
        return new CompraPropia(
                c.id(),
                c.publicacionId(),
                c.socioId(),
                c.nombreDelSocio(),
                c.logoDelSocio(),
                c.titulo(),
                c.imagenUrl(),
                c.monto(),
                c.moneda(),
                c.estado(),
                c.creadaEn(),
                ENTREGADAS.contains(c.estado()) && c.resenaId().isEmpty(),
                c.resenaId(),
                c.venceEn(),
                c.entregadaEn(),
                // Con la decision tomada ya no se entrega por otro camino: no se ofrece el codigo.
                "RETENIDA".equals(c.estado())
                        && c.reclamo().flatMap(ReclamoDeCompra::resultado).isEmpty(),
                sucursal,
                c.pagoRevertidoEn(),
                c.categoriaCodigo(),
                c.reclamo());
    }

    // ------------------------------------------------------------------ compartido por los listados de L2

    static int tamano(Integer limite) {
        return limite == null ? PAGINA_POR_DEFECTO : limite;
    }

    static TransactionTemplate soloLectura(PlatformTransactionManager transacciones) {
        var t = new TransactionTemplate(transacciones);
        t.setReadOnly(true);
        return t;
    }

    static <T> T enLectura(TransactionTemplate t, Datos datos, ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return t.execute(estado -> datos.conContexto(ctx, trabajo));
    }

    /** El texto obligatorio, filtrado; si no queda nada publicable, 422 {@code AP-CU<cu>-03}. */
    static FiltroDeTexto.Resultado publicable(String texto, int casoDeUso) {
        var r = FiltroDeTexto.filtrar(texto == null ? "" : texto);
        if (r.vacio()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(casoDeUso, 3), "Despues de quitar groserias y datos personales no queda texto.");
        }
        return r;
    }

    /** El texto opcional: nulo o en blanco no es texto; si lo hay, tiene que quedar algo publicable. */
    static Optional<FiltroDeTexto.Resultado> publicableOpcional(String texto) {
        if (texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(publicable(texto, 141));
    }

    /** 404 sin contar por que (BOLA): no existe, es ajeno o no esta visible. */
    public static final class NoEncontrado extends RuntimeException {
        public NoEncontrado() {
            super("no encontrado");
        }
    }

    /** Una regla del negocio que el contrato devuelve como 409 (y no como el 422 generico). */
    public static final class Conflicto extends ErrorDeNegocio {
        public Conflicto(CodigoError codigo, String mensaje) {
            super(codigo, mensaje);
        }
    }

    /**
     * Lo que rechaza la BASE traducido al codigo del contrato, nunca a un 500. El caso de uso ya filtra en la escritura
     * ({@code INSERT ... SELECT} y {@code ON CONFLICT DO NOTHING}); esto cubre a quien llegue a la base por otro lado:
     * los triggers de R-PUB-10 / R-PUB-11 (incluida la respuesta que no se edita, A8), las UNIQUE por compra y por
     * denunciante y las de las claves de respuesta y de denuncia (1.4.0). No se loguea el mensaje crudo.
     */
    public static final class RechazosDeLaBase {

        private RechazosDeLaBase() {}

        public static RuntimeException traducir(RuntimeException e) {
            if (!(e instanceof org.jooq.exception.DataAccessException)
                    && !(e instanceof org.springframework.dao.DataAccessException)) {
                return e;
            }
            String mensaje = raiz(e);
            if (mensaje.contains("R-PUB-10") && mensaje.contains("no habilita")) {
                return new Conflicto(CodigoError.de(141, 1), "Esta compra no se puede calificar.");
            }
            if (mensaje.contains("uq_resena_compra_compra_a_aliado_id")) {
                return new Conflicto(CodigoError.de(141, 2), "Esta compra ya tiene su resena.");
            }
            if (mensaje.contains("R-PUB-10") && mensaje.contains("no se edita")) {
                return new Conflicto(CodigoError.de(141, 4), "Esta resena ya tiene respuesta del socio.");
            }
            if (mensaje.contains("uq_resena_compra_clave_respuesta")
                    || mensaje.contains("uq_denuncia_resena_clave_idempotencia")) {
                return new ErrorDeNegocio(CodigoError.de(141, 6), "Esa clave ya identifica otra operacion.");
            }
            if (mensaje.contains("uq_denuncia_resena_denunciante")) {
                return new Conflicto(CodigoError.de(141, 5), "Ya denunciaste esta resena.");
            }
            if (mensaje.contains("R-PUB-11") && mensaje.contains("no habilita")) {
                return new Conflicto(CodigoError.de(142, 1), "No tenes compras entregadas de este socio.");
            }
            return e;
        }

        private static String raiz(Throwable e) {
            Throwable actual = e;
            while (actual.getCause() != null && actual.getCause() != actual) {
                actual = actual.getCause();
            }
            return String.valueOf(actual.getMessage());
        }
    }

    /** Una pagina y el cursor de la siguiente (vacio si no hay mas). */
    public record Pagina<T>(List<T> items, Optional<String> proximoCursor) {

        /** {@code filas} trae hasta {@code n + 1}: si sobra una, hay pagina siguiente y el cursor es la ultima mostrada. */
        static <T> Pagina<T> de(List<T> filas, int n, Function<T, Cursor> cursorDe) {
            if (filas.size() <= n) {
                return new Pagina<>(filas, Optional.empty());
            }
            List<T> visibles = filas.subList(0, n);
            return new Pagina<>(
                    List.copyOf(visibles),
                    Optional.of(cursorDe.apply(visibles.get(n - 1)).texto()));
        }

        <R> Pagina<R> mapear(Function<T, R> f) {
            return new Pagina<>(items.stream().map(f).toList(), proximoCursor);
        }
    }

    /**
     * Cursor opaco de los listados de L2: base64url de {@code (lista, creada_en, id)}. Atado a la lista que lo emitio:
     * el de «Mis compras» no sirve en las resenas de un socio. Mal formado o de otra lista → {@link CursorInvalido}
     * (400 {@code AP-CU140-05}, el codigo que fija el contrato 1.3.0 para todo cursor invalido).
     */
    public record Cursor(String lista, OffsetDateTime fecha, UUID id) {

        static final String MIS_COMPRAS = "mis-compras";
        static final String RESENAS_PUBLICACION = "resenas-publicacion";
        static final String RESENAS_SOCIO = "resenas-socio";
        static final String SUGERENCIAS_SOCIO = "sugerencias-socio";
        static final String MIS_SUGERENCIAS = "mis-sugerencias";
        static final String GUARDADOS = "guardados";

        String texto() {
            String plano = lista + "|" + fecha + "|" + id;
            return Base64.getUrlEncoder().withoutPadding().encodeToString(plano.getBytes(StandardCharsets.UTF_8));
        }

        static Optional<Cursor> leer(String lista, String cursor) {
            if (cursor == null) {
                return Optional.empty();
            }
            try {
                String[] partes =
                        new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|", -1);
                if (partes.length != 3 || !partes[0].equals(lista)) {
                    throw new CursorInvalido();
                }
                return Optional.of(new Cursor(lista, OffsetDateTime.parse(partes[1]), UUID.fromString(partes[2])));
            } catch (IllegalArgumentException | DateTimeParseException e) {
                throw new CursorInvalido();
            }
        }
    }

    /** 400 {@code AP-CU140-05}: el cursor no es uno que emitio esta lista. */
    public static final class CursorInvalido extends RuntimeException {
        public CursorInvalido() {
            super("cursor invalido");
        }
    }

    /** Lo que la persona ve de una compra suya: sin billetera ni retencion (respuesta minima). */
    public record CompraPropia(
            UUID compraId,
            UUID publicacionId,
            UUID socioId,
            String nombreDelSocio,
            Optional<String> logoDelSocio,
            String titulo,
            Optional<String> imagenUrl,
            BigDecimal monto,
            String moneda,
            String estado,
            OffsetDateTime creadaEn,
            boolean puedeCalificar,
            Optional<UUID> resenaId,
            Optional<OffsetDateTime> venceEn,
            Optional<OffsetDateTime> entregadaEn,
            boolean puedeRetirar,
            Optional<Sucursal> sucursal,
            Optional<OffsetDateTime> pagoRevertidoEn,
            Optional<String> categoriaCodigo,
            Optional<ReclamoDeCompra> reclamo) {}
}
