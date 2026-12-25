package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.socios.aplicacion.CU147ProductosDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.CU150AnaliticaDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.ConfiguracionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.VentasDelSocio;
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
import org.springframework.beans.factory.ObjectProvider;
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

    protected SesionDeLaPeticion sesion;
    private ObjectProvider<CU147ProductosDelSocio> cu147;
    private ObjectProvider<ConfiguracionDeSocios> configuracion;
    private ObjectProvider<VentasDelSocio> ventas;
    private ObjectProvider<CU150AnaliticaDelSocio> cu150;

    /** Por setter y {@link ObjectProvider}: los cortes web que no ejercitan estas rutas no declaran sus dobles. */
    @Autowired
    public void conSesion(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU147ProductosDelSocio> cu147,
            ObjectProvider<ConfiguracionDeSocios> configuracion,
            ObjectProvider<VentasDelSocio> ventas,
            ObjectProvider<CU150AnaliticaDelSocio> cu150) {
        this.sesion = sesion;
        this.cu150 = cu150;
        this.ventas = ventas;
        this.cu147 = cu147;
        this.configuracion = configuracion;
    }

    private String urlImagenes() {
        var c = configuracion.getIfAvailable();
        return c == null ? "" : c.urlImagenes();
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
        Traza.marcarCasoDeUso("CU-147", "estado");
        var p = cu147.getObject()
                .cambiarEstado(
                        socioId,
                        publicacionId,
                        entradaEstadoDeProducto.getAccion().getValue(),
                        sesion.actual(),
                        operador());
        return ResponseEntity.ok(MapeoDeProductos.producto(p, urlImagenes()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> crearProductoDelSocio(
            UUID socioId, UUID idempotencyKey, EntradaProductoDelSocio entradaProductoDelSocio) {
        Traza.marcarCasoDeUso("CU-147", "crear");
        var p = cu147.getObject()
                .crear(
                        socioId,
                        MapeoDeProductos.datos(entradaProductoDelSocio),
                        idempotencyKey.toString(),
                        sesion.actual(),
                        operador());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeProductos.producto(p, urlImagenes()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> editarProductoDelSocio(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, EntradaEdicionDeProducto entradaEdicionDeProducto) {
        Traza.marcarCasoDeUso("CU-147", "editar");
        var p = cu147.getObject()
                .editar(
                        socioId,
                        publicacionId,
                        MapeoDeProductos.datos(entradaEdicionDeProducto),
                        sesion.actual(),
                        operador());
        return ResponseEntity.ok(MapeoDeProductos.producto(p, urlImagenes()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<PaginaDeProductosDelSocio> listarProductosDelSocio(
            UUID socioId, String estado, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-147", "listar");
        return ResponseEntity.ok(MapeoDeProductos.pagina(
                cu147.getObject().listar(socioId, estado, limite, cursor, sesion.actual(), operador()), urlImagenes()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeResenas> listarResenasDelPortal(
            UUID socioId, Boolean sinResponder, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-150", "resenas");
        return ResponseEntity.ok(MapeoDeAnalitica.resenas(cu150.getObject()
                .resenas(socioId, Boolean.TRUE.equals(sinResponder), limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeSugerencias> listarSugerenciasDelPortal(
            UUID socioId, String estado, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-150", "sugerencias");
        return ResponseEntity.ok(MapeoDeAnalitica.sugerencias(
                cu150.getObject().sugerencias(socioId, estado, limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeVentasDelSocio> listarVentasDelSocio(
            UUID socioId, String estado, Integer limite, String cursor) {
        Traza.marcarCasoDeUso("CU-148", "ventas");
        return ResponseEntity.ok(
                MapeoDeVentas.pagina(ventas.getObject().listar(socioId, estado, limite, cursor, sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<Void> marcarSugerenciaLeida(UUID socioId, UUID sugerenciaId) {
        Traza.marcarCasoDeUso("CU-150", "leida");
        cu150.getObject().marcarLeida(socioId, sugerenciaId, sesion.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ResenaPublica> responderResenaDesdeElPortal(
            UUID socioId, UUID resenaId, UUID idempotencyKey, EntradaRespuestaResena entradaRespuestaResena) {
        Traza.marcarCasoDeUso("CU-150", "responder");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(MapeoDeAnalitica.resena(cu150.getObject()
                        .responder(
                                socioId,
                                resenaId,
                                entradaRespuestaResena.getTexto(),
                                idempotencyKey.toString(),
                                sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ProductoDelSocio> subirImagenDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, MultipartFile archivo) {
        Traza.marcarCasoDeUso("CU-147", "imagen");
        byte[] datos;
        try {
            datos = archivo == null ? new byte[0] : archivo.getBytes();
        } catch (java.io.IOException ilegible) {
            datos = new byte[0];
        }
        var p = cu147.getObject().imagen(socioId, publicacionId, datos, sesion.actual(), operador());
        return ResponseEntity.ok(MapeoDeProductos.producto(p, urlImagenes()));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<AnaliticaDelSocio> verAnaliticaDelSocio(UUID socioId, LocalDate desde, LocalDate hasta) {
        Traza.marcarCasoDeUso("CU-150", "analitica");
        return ResponseEntity.ok(
                MapeoDeAnalitica.analitica(cu150.getObject().ver(socioId, desde, hasta, sesion.actual())));
    }
}
