package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.publicidad.web.generado.SociosApi;
import bo.aportaya.publicidad.web.generado.modelo.AnaliticaDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeProducto;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEstadoDeProducto;
import bo.aportaya.publicidad.web.generado.modelo.EntradaProductoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRespuestaResena;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeProductosDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeResenas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeSugerencias;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeVentasDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.ProductoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.ResenaPublica;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * MKT Ola 2 (CU-147, CU-148 ventas y CU-150): las rutas del portal del socio sobre productos, ventas, analitica, resenas y
 * sugerencias. Base abstracta del lote L1 para que ningun controlador pase el tope de 300 lineas del barrido (mismo
 * patron que {@code RutasDeLaTienda}); {@code SociosController} la hereda por {@code RutasDelExpedienteDeSocio}.
 * Delgada: traduce y delega en {@code bo.aportaya.publicidad.socios}. Cada ruta conserva su {@code @Permiso} y su
 * {@code @PermisoAlternativo}; el control a nivel de objeto (el rol EN ese socio) lo resuelve {@code RolesDelSocio}.
 */
public abstract class RutasDelPortalDelSocio implements SociosApi {

    private static final ResponseEntity<Object> PENDIENTE =
            ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();

    protected SesionDeLaPeticion sesion;

    /** Por setter: los cortes web que no ejercitan estas rutas no declaran sus dobles. */
    @Autowired
    public void conSesion(SesionDeLaPeticion sesion) {
        this.sesion = sesion;
    }

    /** Si la sesion trae el permiso del operador: las rutas del portal lo admiten como alternativo (RolesDelSocio). */
    protected boolean operador() {
        return sesion.permisos().contains("PUBLICIDAD_ANUNCIANTES");
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> cambiarEstadoDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, EntradaEstadoDeProducto entradaEstadoDeProducto) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> crearProductoDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaProductoDelSocio entradaProductoDelSocio) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> editarProductoDelSocio(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, EntradaEdicionDeProducto entradaEdicionDeProducto) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<PaginaDeProductosDelSocio> listarProductosDelSocio(
            UUID socioId, String estado, Integer limite, String cursor) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeResenas> listarResenasDelPortal(
            UUID socioId, Boolean sinResponder, Integer limite, String cursor) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeSugerencias> listarSugerenciasDelPortal(
            UUID socioId, String estado, Integer limite, String cursor) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeVentasDelSocio> listarVentasDelSocio(
            UUID socioId, String estado, Integer limite, String cursor) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<Void> marcarSugerenciaLeida(UUID socioId, UUID sugerenciaId) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ResenaPublica> responderResenaDesdeElPortal(
            UUID socioId, UUID resenaId, UUID idempotencyKey, EntradaRespuestaResena entradaRespuestaResena) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> subirImagenDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, MultipartFile archivo) {
        return pendiente();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<AnaliticaDelSocio> verAnaliticaDelSocio(UUID socioId, LocalDate desde, LocalDate hasta) {
        return pendiente();
    }

    @SuppressWarnings("unchecked")
    protected static <T> ResponseEntity<T> pendiente() {
        return (ResponseEntity<T>) PENDIENTE;
    }
}
