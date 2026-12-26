package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.Cursor;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio.Tope;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio;
import bo.aportaya.publicidad.socios.dominio.ProductoDelSocio.Datos;
import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila;
import bo.aportaya.publicidad.socios.infraestructura.ExpedienteKybRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ImportacionesRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.ProductosDelSocioRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-147 · Gestionar los productos del socio. ADMIN y VENTAS (o el operador); ATENCION → 403 AP-CU147-04; quien no
 * representa al socio → 404. Alta con pieza PENDIENTE de moderacion (CU-112) y publicacion BORRADOR en BOB con precio
 * {@code BigDecimal} (regla 91.1.1); imagen por tipo real (JPEG, PNG, WebP; ≤ 5 MB). Las transiciones llevan la
 * precondicion en la escritura (el estado que se leyo): de dos simultaneas gana una y la otra recibe 409 AP-CU147-01.
 * R-PUB-04 (publicar exige la pieza APROBADA), R-PUB-07 (BOB y vigencia coherente) y R-PUB-09 (categoria codificada).
 */
@Service
public class CU147ProductosDelSocio {

    public static final int IMAGEN_MAXIMA = 5 * 1024 * 1024;
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");
    private static final Map<String, List<String>> ACCIONES = Map.of(
            "PUBLICAR", List.of("BORRADOR"),
            "PAUSAR", List.of("PUBLICADA"),
            "REANUDAR", List.of("PAUSADA"),
            "RETIRAR", List.of("BORRADOR", "PUBLICADA", "PAUSADA"));
    private static final Map<String, String> DESTINO =
            Map.of("PUBLICAR", "PUBLICADA", "PAUSAR", "PAUSADA", "REANUDAR", "PUBLICADA", "RETIRAR", "RETIRADA");

    private static final String SIN_PERMISO = "AP-CU147-04";

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final ProductosDelSocioRepositorio productos;
    private final ImportacionesRepositorio importaciones;
    private final ExpedienteKybRepositorio expedientes;
    private final LimitesDelPaquete limites;
    private final AlmacenDelSocio almacen;
    private final Reloj reloj;

    public CU147ProductosDelSocio(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            ProductosDelSocioRepositorio productos,
            ImportacionesRepositorio importaciones,
            ExpedienteKybRepositorio expedientes,
            LimitesDelPaquete limites,
            AlmacenDelSocio almacen,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.productos = productos;
        this.importaciones = importaciones;
        this.expedientes = expedientes;
        this.limites = limites;
        this.almacen = almacen;
        this.reloj = reloj;
    }

    public record Pagina(List<ProductoDelSocio> items, Optional<String> proximoCursor) {}

    public Pagina listar(UUID socioId, String estado, Integer limite, String cursor, ContextoSesion ctx, boolean op) {
        if (estado != null
                && !Set.of("BORRADOR", "PUBLICADA", "PAUSADA", "RETIRADA").contains(estado)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Estado desconocido.", Map.of("campo", "estado"));
        }
        int n = Cursor.limite(limite, 20, 100);
        Optional<Cursor> desde = Cursor.leer(cursor);
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, op, PermisoDelSocio.PRODUCTOS_VER, SIN_PERMISO);
            var filas = productos.listar(
                    dsl,
                    socioId,
                    estado,
                    desde.map(Cursor::marca).orElse(null),
                    desde.map(Cursor::id).orElse(null),
                    n + 1);
            Optional<String> proximo = filas.size() > n
                    ? Optional.of(new Cursor(
                                    filas.get(n - 1).creadaEn(),
                                    filas.get(n - 1).publicacionId())
                            .codificar())
                    : Optional.empty();
            return new Pagina(filas.subList(0, Math.min(n, filas.size())), proximo);
        });
    }

    public ProductoDelSocio crear(UUID socioId, Datos d, String clave, ContextoSesion ctx, boolean op) {
        validar(d);
        UUID publicacion = UUID.nameUUIDFromBytes(("producto-socio:" + clave).getBytes(StandardCharsets.UTF_8));
        UUID pieza = UUID.nameUUIDFromBytes(("pieza-socio:" + clave).getBytes(StandardCharsets.UTF_8));
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, op, PermisoDelSocio.PRODUCTOS_EDITAR, SIN_PERMISO);
            limites.ordenarAltas(dsl, socioId);
            var previo = productos.deSocio(dsl, socioId, publicacion);
            if (previo.isPresent()) {
                return previo.get(); // la misma clave: el mismo producto
            }
            String estado = importaciones.estadoDelSocio(dsl, socioId).orElseThrow(ErrorDeSocio::noEncontrado);
            if ("SUSPENDIDO".equals(estado) || "DADO_DE_BAJA".equals(estado)) {
                throw new ErrorDeNegocio(CodigoError.de(144, 4), "El socio no puede cargar productos en su estado.");
            }
            UUID categoria = categoria(dsl, d.categoria());
            limites.exigirCupo(dsl, socioId, Tope.PRODUCTOS, () -> productos.vivos(dsl, socioId));
            limites.exigirCategoria(dsl, socioId, d.categoria());
            UUID anunciante = importaciones.anuncianteDe(dsl, socioId).orElseGet(() -> {
                expedientes.asegurarAnunciante(
                        dsl, socioId, importaciones.razonSocial(dsl, socioId).orElseThrow(), ahora());
                return importaciones.anuncianteDe(dsl, socioId).orElseThrow();
            });
            productos.crear(dsl, publicacion, pieza, socioId, anunciante, d, categoria, hasta(d), ahora());
            return productos
                    .deSocio(dsl, socioId, publicacion)
                    .filter(p -> p.titulo().equals(d.titulo()))
                    .orElseThrow(() ->
                            new ErrorDeNegocio(CodigoError.de(143, 2), "Esa clave ya identifica otra operacion."));
        });
    }

    public ProductoDelSocio editar(UUID socioId, UUID publicacionId, Datos d, ContextoSesion ctx, boolean op) {
        validarEdicion(d);
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, op, PermisoDelSocio.PRODUCTOS_EDITAR, SIN_PERMISO);
            ProductoDelSocio p = productos.deSocio(dsl, socioId, publicacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if ("RETIRADA".equals(p.estado())) {
                throw transicionNoAdmitida();
            }
            UUID categoria = d.categoria() == null ? null : categoria(dsl, d.categoria());
            if (d.categoria() != null && !d.categoria().equals(p.categoria())) {
                limites.exigirCategoria(dsl, socioId, d.categoria());
            }
            productos.editarPublicacion(
                    dsl,
                    socioId,
                    publicacionId,
                    d.precio(),
                    d.stock(),
                    d.stock() != null,
                    d.entregaEstimadaDias(),
                    categoria,
                    hasta(d),
                    d.vigenteHasta() != null);
            if (d.titulo() != null || d.texto() != null) {
                productos.editarContenido(dsl, socioId, publicacionId, d.titulo(), d.texto(), null);
            }
            return productos.deSocio(dsl, socioId, publicacionId).orElseThrow();
        });
    }

    public ProductoDelSocio imagen(UUID socioId, UUID publicacionId, byte[] datos, ContextoSesion ctx, boolean op) {
        tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, op, PermisoDelSocio.PRODUCTOS_EDITAR, SIN_PERMISO);
            ProductoDelSocio p = productos.deSocio(dsl, socioId, publicacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if ("RETIRADA".equals(p.estado())) {
                throw transicionNoAdmitida();
            }
            return p;
        });
        FotosDelProducto.Archivo archivo = FotosDelProducto.admitida(datos);
        String clave;
        try {
            clave = almacen.guardar("socios/" + socioId + "/productos", archivo.datos(), archivo.tipo());
        } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
            throw CU143AltaDeSocioConKyb.fotoNoGuardada();
        }
        return tx.en(ctx, dsl -> {
            if (productos.editarContenido(dsl, socioId, publicacionId, null, null, clave) != 1) {
                throw transicionNoAdmitida();
            }
            return productos.deSocio(dsl, socioId, publicacionId).orElseThrow();
        });
    }

    public ProductoDelSocio cambiarEstado(
            UUID socioId, UUID publicacionId, String accion, ContextoSesion ctx, boolean op) {
        if (!ACCIONES.containsKey(accion)) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Accion desconocida.", Map.of("campo", "accion"));
        }
        return tx.en(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, op, PermisoDelSocio.PRODUCTOS_PUBLICAR, SIN_PERMISO);
            ProductoDelSocio p = productos.deSocio(dsl, socioId, publicacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (!ACCIONES.get(accion).contains(p.estado())) {
                throw transicionNoAdmitida();
            }
            boolean exigeAprobada = "PUBLICAR".equals(accion) || "REANUDAR".equals(accion);
            if (exigeAprobada && !"APROBADA".equals(p.estadoModeracion())) {
                throw ErrorDeSocio.conflicto("AP-CU147-02", "La imagen y el texto todavia no fueron aprobados.");
            }
            if (productos.transicion(dsl, socioId, publicacionId, p.estado(), DESTINO.get(accion), exigeAprobada)
                    != 1) {
                if (exigeAprobada
                        && !"ACTIVO"
                                .equals(productos.estadoDelSocio(dsl, socioId).orElse(""))) {
                    throw ErrorDeSocio.noOperable(); // un socio SUSPENDIDO o de baja no pone productos a la venta
                }
                throw transicionNoAdmitida(); // otra accion gano: el estado ya no es el que se leyo
            }
            return productos.deSocio(dsl, socioId, publicacionId).orElseThrow();
        });
    }

    // ------------------------------------------------------------------ apoyo

    private UUID categoria(DSLContext dsl, String codigo) {
        return productos
                .categoria(dsl, codigo)
                .orElseThrow(
                        () -> new ErrorDeNegocio(CodigoError.de(147, 3), "Esa categoria no existe o no esta activa."));
    }

    private void validar(Datos d) {
        validarEdicion(d);
        if (d.titulo() == null || d.precio() == null || d.entregaEstimadaDias() == null || d.categoria() == null) {
            throw new ErrorDeSocio(400, "AP-VAL-01", "Faltan datos obligatorios del producto.");
        }
    }

    private void validarEdicion(Datos d) {
        if (d.precio() != null && d.precio().signum() <= 0) {
            throw campo("precio", "El precio tiene que ser mayor que cero.");
        }
        if (d.texto() != null && d.texto().length() > ValidadorDeFila.TEXTO_MAXIMO) {
            throw campo("texto", "La descripcion tiene mas de 300 caracteres."); // brecha L1-B1
        }
        if (d.vigenteHasta() != null
                && !d.vigenteHasta().isAfter(reloj.ahora().atZone(LA_PAZ).toLocalDate())) {
            throw campo("vigenteHasta", "La vigencia tiene que ser futura.");
        }
    }

    private static ErrorDeSocio campo(String campo, String mensaje) {
        return new ErrorDeSocio(400, "AP-VAL-01", mensaje, Map.of("campo", campo));
    }

    private static OffsetDateTime hasta(Datos d) {
        return d.vigenteHasta() == null
                ? null
                : d.vigenteHasta().plusDays(1).atStartOfDay(LA_PAZ).toOffsetDateTime();
    }

    private static ErrorDeSocio transicionNoAdmitida() {
        return ErrorDeSocio.conflicto("AP-CU147-01", "Esa accion no aplica al estado actual del producto.");
    }

    private OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
