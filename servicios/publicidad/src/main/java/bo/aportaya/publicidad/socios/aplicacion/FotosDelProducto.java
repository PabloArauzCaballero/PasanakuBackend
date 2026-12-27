package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ArchivoPorLeer;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.ImagenSinMetadatos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.FotoDelProducto;
import bo.aportaya.publicidad.socios.dominio.MedidasDeImagen;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.TipoRealDeArchivo;
import bo.aportaya.publicidad.socios.infraestructura.FotosDelProductoRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-147 6 · las fotos adicionales de un producto. Cada una es su propia pieza creativa: se modera por separado (R-PUB-04)
 * y sumarla no saca el producto de la venta. La portada es la pieza de la publicacion y se cambia por
 * {@link CU147ProductosDelSocio#imagen}. Mismo control que los productos: ADMIN y VENTAS (o el operador).
 */
@Service
public class FotosDelProducto {

    /** R-PUB-18: ademas de la portada. */
    public static final int ADICIONALES = 9;

    private static final Set<String> IMAGENES =
            Set.of(TipoRealDeArchivo.JPEG, TipoRealDeArchivo.PNG, TipoRealDeArchivo.WEBP);

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final FotosDelProductoRepositorio fotos;
    private final AlmacenDelSocio almacen;
    private final Reloj reloj;

    public FotosDelProducto(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            FotosDelProductoRepositorio fotos,
            AlmacenDelSocio almacen,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.fotos = fotos;
        this.almacen = almacen;
        this.reloj = reloj;
    }

    /** Los bytes que se guardan de una foto: tipo real admitido, hasta 5 MB y sin metadatos (la ubicacion incluida). */
    record Archivo(byte[] datos, String tipo) {}

    static void exigirPeso(ArchivoPorLeer archivo) {
        if (archivo.pesaMasDe(CU147ProductosDelSocio.IMAGEN_MAXIMA)) {
            throw new ErrorDeSocio(413, "AP-VAL-02", "La imagen pasa de 5 MB.", Map.of("campo", "archivo"));
        }
    }

    static Archivo admitida(byte[] datos) {
        return TipoRealDeArchivo.de(datos)
                .filter(IMAGENES::contains)
                .flatMap(tipo -> ImagenSinMetadatos.de(datos, tipo).map(limpia -> new Archivo(limpia, tipo)))
                .filter(a -> MedidasDeImagen.admite(a.datos(), a.tipo()))
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(147, 5),
                        "La imagen tiene que ser un JPEG, PNG o WebP que se pueda abrir, de hasta 25 megapixeles."));
    }

    /** El peso se mira antes de leer; lo leido se limpia y se guarda con su lugar en memoria reservado (127). */
    static String guardar(AlmacenDelSocio almacen, UUID socioId, ArchivoPorLeer subido) {
        exigirPeso(subido);
        return subido.leer(datos -> {
            Archivo archivo = admitida(datos);
            try {
                return almacen.guardar("socios/" + socioId + "/productos", archivo.datos(), archivo.tipo());
            } catch (AlmacenDelSocio.AlmacenNoDisponible caido) {
                throw CU143AltaDeSocioConKyb.fotoNoGuardada();
            }
        });
    }

    public List<FotoDelProducto> listar(UUID socioId, UUID publicacionId, ContextoSesion ctx, boolean operador) {
        return tx.en(ctx, dsl -> {
            exigir(dsl, socioId, ctx, operador, PermisoDelSocio.PRODUCTOS_VER);
            return deProducto(dsl, socioId, publicacionId);
        });
    }

    public List<FotoDelProducto> agregar(
            UUID socioId,
            UUID publicacionId,
            ArchivoPorLeer subido,
            String textoAlternativo,
            String clave,
            ContextoSesion ctx,
            boolean operador) {
        UUID id = UUID.nameUUIDFromBytes(("foto-producto:" + clave).getBytes(StandardCharsets.UTF_8));
        // Antes de subir nada al almacen: que pueda, que el producto exista y que no sea un reintento.
        boolean repetida = tx.en(ctx, dsl -> {
            exigir(dsl, socioId, ctx, operador, PermisoDelSocio.PRODUCTOS_EDITAR);
            exigirEditable(dsl, socioId, publicacionId, false);
            return fotos.existe(dsl, publicacionId, id);
        });
        if (repetida) {
            return listar(socioId, publicacionId, ctx, operador);
        }
        String objeto = guardar(almacen, socioId, subido);
        return tx.en(ctx, dsl -> {
            exigir(dsl, socioId, ctx, operador, PermisoDelSocio.PRODUCTOS_EDITAR);
            exigirEditable(dsl, socioId, publicacionId, true);
            if (!fotos.existe(dsl, publicacionId, id)) {
                int lugar = fotos.primerLugarLibre(dsl, publicacionId, ADICIONALES)
                        .orElseThrow(() -> new ErrorDeNegocio(
                                CodigoError.de(147, 6), "El producto ya tiene " + (ADICIONALES + 1) + " fotos."));
                fotos.agregar(
                        dsl,
                        id,
                        publicacionId,
                        objeto,
                        textoAlternativo,
                        lugar,
                        reloj.ahora().atOffset(ZoneOffset.UTC));
            }
            return deProducto(dsl, socioId, publicacionId);
        });
    }

    public List<FotoDelProducto> ordenar(
            UUID socioId, UUID publicacionId, List<UUID> orden, ContextoSesion ctx, boolean operador) {
        return tx.en(ctx, dsl -> {
            exigir(dsl, socioId, ctx, operador, PermisoDelSocio.PRODUCTOS_EDITAR);
            exigirEditable(dsl, socioId, publicacionId, true);
            var actuales = new HashSet<>(fotos.adicionales(dsl, publicacionId));
            if (orden.size() != actuales.size() || !actuales.equals(new HashSet<>(orden))) {
                throw ErrorDeSocio.conflicto(
                        "AP-CU147-07", "Las fotos cambiaron. Volve a cargarlas y ordenalas de nuevo.");
            }
            for (int i = 0; i < orden.size(); i++) {
                fotos.mover(dsl, publicacionId, orden.get(i), i + 1);
            }
            return deProducto(dsl, socioId, publicacionId);
        });
    }

    public void quitar(UUID socioId, UUID publicacionId, UUID fotoId, ContextoSesion ctx, boolean operador) {
        tx.en(ctx, dsl -> {
            exigir(dsl, socioId, ctx, operador, PermisoDelSocio.PRODUCTOS_EDITAR);
            fotos.bloquear(dsl, socioId, publicacionId).orElseThrow(ErrorDeSocio::noEncontrado);
            fotos.quitar(dsl, publicacionId, fotoId, reloj.ahora().atOffset(ZoneOffset.UTC));
            return null;
        });
    }

    /** El objeto de una foto propia, en cualquier estado de moderacion. */
    public String objeto(UUID socioId, UUID publicacionId, UUID fotoId, ContextoSesion ctx, boolean operador) {
        return tx.en(ctx, dsl -> {
            exigir(dsl, socioId, ctx, operador, PermisoDelSocio.PRODUCTOS_VER);
            return deProducto(dsl, socioId, publicacionId).stream()
                    .filter(f -> f.id().equals(fotoId))
                    .map(FotoDelProducto::objeto)
                    .findFirst()
                    .orElseThrow(ErrorDeSocio::noEncontrado);
        });
    }

    private List<FotoDelProducto> deProducto(DSLContext dsl, UUID socioId, UUID publicacionId) {
        var todas = fotos.delProducto(dsl, socioId, publicacionId);
        if (todas.isEmpty()) {
            throw ErrorDeSocio.noEncontrado(); // todo producto tiene al menos la pieza de portada
        }
        return todas.stream().filter(FotoDelProducto::conArchivo).toList();
    }

    private void exigirEditable(DSLContext dsl, UUID socioId, UUID publicacionId, boolean bloquear) {
        String estado = (bloquear
                        ? fotos.bloquear(dsl, socioId, publicacionId)
                        : fotos.estado(dsl, socioId, publicacionId))
                .orElseThrow(ErrorDeSocio::noEncontrado);
        if ("RETIRADA".equals(estado)) {
            throw ErrorDeSocio.conflicto("AP-CU147-01", "El producto esta retirado: ya no se edita.");
        }
    }

    private void exigir(DSLContext dsl, UUID socioId, ContextoSesion ctx, boolean operador, PermisoDelSocio permiso) {
        roles.exigir(dsl, socioId, ctx, operador, permiso, "AP-CU147-04");
    }
}
