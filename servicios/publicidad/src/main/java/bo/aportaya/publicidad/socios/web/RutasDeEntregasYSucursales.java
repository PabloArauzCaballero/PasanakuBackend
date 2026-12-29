package bo.aportaya.publicidad.socios.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import bo.aportaya.publicidad.aplicacion.ImagenesDeLaTienda;
import bo.aportaya.publicidad.socios.aplicacion.CU168Sucursales;
import bo.aportaya.publicidad.socios.aplicacion.EntregasDelSocio;
import bo.aportaya.publicidad.socios.aplicacion.FotosDelProducto;
import bo.aportaya.publicidad.socios.dominio.FotoDelProducto;
import bo.aportaya.publicidad.web.generado.SociosApi;
import bo.aportaya.publicidad.web.generado.modelo.EntradaConfirmacionDeEntrega;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeSucursal;
import bo.aportaya.publicidad.web.generado.modelo.EntradaOrdenDeFotos;
import bo.aportaya.publicidad.web.generado.modelo.EntradaReclamoDeEntrega;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSucursal;
import bo.aportaya.publicidad.web.generado.modelo.FotoDeProducto;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeFotos;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeSucursales;
import bo.aportaya.publicidad.web.generado.modelo.ReclamoDeVenta;
import bo.aportaya.publicidad.web.generado.modelo.Sucursal;
import bo.aportaya.publicidad.web.generado.modelo.VentaDelSocio;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * Las rutas del portal que sumo el contrato 4.0.0: confirmar entregas (CU-167), sucursales (CU-168) y fotos (CU-147 6).
 * Aparte de {@link RutasDelPortalDelSocio} por el tope de lineas del barrido. Traduce y delega; el rol EN ese negocio lo
 * resuelve cada caso de uso.
 */
public abstract class RutasDeEntregasYSucursales implements SociosApi {

    protected SesionDeLaPeticion sesion;
    private ObjectProvider<EntregasDelSocio> entregas;
    private ObjectProvider<CU168Sucursales> cu168;
    private ObjectProvider<FotosDelProducto> fotos;
    private ObjectProvider<ImagenesDeLaTienda> imagenes;

    @Autowired
    public void conEntregas(
            SesionDeLaPeticion sesion,
            ObjectProvider<EntregasDelSocio> entregas,
            ObjectProvider<CU168Sucursales> cu168,
            ObjectProvider<FotosDelProducto> fotos,
            ObjectProvider<ImagenesDeLaTienda> imagenes) {
        this.sesion = sesion;
        this.entregas = entregas;
        this.cu168 = cu168;
        this.fotos = fotos;
        this.imagenes = imagenes;
    }

    private ObjectProvider<CU162ReclamoDeEntrega> reclamos;

    @Autowired
    public void conReclamos(ObjectProvider<CU162ReclamoDeEntrega> reclamos) {
        this.reclamos = reclamos;
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ReclamoDeVenta> reclamarEntregaDeVenta(
            UUID socioId, UUID compraId, UUID idempotencyKey, EntradaReclamoDeEntrega cuerpo) {
        Traza.marcarCasoDeUso("CU-162", compraId.toString());
        var r = reclamos.getObject().reclamar(socioId, compraId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.ok(new ReclamoDeVenta(r.reclamoId(), r.compraId(), r.responderHasta()));
    }

    /** Si la sesion trae el permiso del operador: las rutas del portal lo admiten como alternativo (RolesDelSocio). */
    protected boolean operador() {
        return sesion.permisos().contains("PUBLICIDAD_ANUNCIANTES");
    }

    // ------------------------------------------------------------------ CU-167

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<VentaDelSocio> confirmarEntregaDeVenta(
            UUID socioId, UUID compraId, UUID idempotencyKey, EntradaConfirmacionDeEntrega cuerpo) {
        Traza.marcarCasoDeUso("CU-167", compraId.toString());
        return ResponseEntity.ok(MapeoDeVentas.venta(entregas.getObject()
                .confirmar(socioId, compraId, cuerpo.getCodigo(), idempotencyKey.toString(), sesion.actual())));
    }

    // ------------------------------------------------------------------ CU-168

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<ListaDeSucursales> listarSucursalesDelPortal(UUID socioId) {
        Traza.marcarCasoDeUso("CU-168", "listar");
        return ResponseEntity.ok(MapeoDeSucursales.lista(cu168.getObject().delPortal(socioId, sesion.actual())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<Sucursal> crearSucursal(UUID socioId, UUID idempotencyKey, EntradaSucursal cuerpo) {
        Traza.marcarCasoDeUso("CU-168", "crear");
        var s = cu168.getObject()
                .crear(socioId, MapeoDeSucursales.datos(cuerpo), idempotencyKey.toString(), sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeSucursales.sucursal(s));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<Sucursal> editarSucursal(
            UUID socioId, UUID sucursalId, UUID idempotencyKey, EntradaEdicionDeSucursal cuerpo) {
        Traza.marcarCasoDeUso("CU-168", "editar");
        boolean activa = cuerpo.getEstado() == EntradaEdicionDeSucursal.EstadoEnum.ACTIVA;
        return ResponseEntity.ok(MapeoDeSucursales.sucursal(cu168.getObject()
                .editar(socioId, sucursalId, MapeoDeSucursales.datos(cuerpo), activa, sesion.actual())));
    }

    // ------------------------------------------------------------------ CU-147 · fotos

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ListaDeFotos> listarFotosDeProducto(UUID socioId, UUID publicacionId) {
        Traza.marcarCasoDeUso("CU-147", "fotos");
        return ResponseEntity.ok(lista(fotos.getObject().listar(socioId, publicacionId, sesion.actual(), operador())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ListaDeFotos> agregarFotoDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, MultipartFile archivo, String textoAlternativo) {
        Traza.marcarCasoDeUso("CU-147", "agregar-foto");
        String texto = textoAlternativo == null || textoAlternativo.isBlank() ? null : textoAlternativo.strip();
        var todas = fotos.getObject()
                .agregar(
                        socioId,
                        publicacionId,
                        RutasDelPortalDelSocio.porLeer(archivo),
                        texto,
                        idempotencyKey.toString(),
                        sesion.actual(),
                        operador());
        return ResponseEntity.status(HttpStatus.CREATED).body(lista(todas));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<ListaDeFotos> ordenarFotosDeProducto(
            UUID socioId, UUID publicacionId, UUID idempotencyKey, EntradaOrdenDeFotos cuerpo) {
        Traza.marcarCasoDeUso("CU-147", "ordenar-fotos");
        return ResponseEntity.ok(lista(
                fotos.getObject().ordenar(socioId, publicacionId, cuerpo.getFotos(), sesion.actual(), operador())));
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<Void> quitarFotoDeProducto(UUID socioId, UUID publicacionId, UUID fotoId) {
        Traza.marcarCasoDeUso("CU-147", "quitar-foto");
        fotos.getObject().quitar(socioId, publicacionId, fotoId, sesion.actual(), operador());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<Resource> verFotoDeProducto(UUID socioId, UUID publicacionId, UUID fotoId) {
        Traza.marcarCasoDeUso("CU-147", "ver-foto");
        String objeto = fotos.getObject().objeto(socioId, publicacionId, fotoId, sesion.actual(), operador());
        return RespuestaDeImagen.privada(imagenes.getObject().leer(objeto));
    }

    private static ListaDeFotos lista(List<FotoDelProducto> todas) {
        return new ListaDeFotos(todas.stream()
                .map(f -> new FotoDeProducto(
                                f.id(),
                                f.portada(),
                                FotoDeProducto.EstadoModeracionEnum.fromValue(
                                        "PENDIENTE".equals(f.estadoModeracion())
                                                ? "EN_REVISION"
                                                : f.estadoModeracion()))
                        .textoAlternativo(f.textoAlternativo())
                        .motivoRechazo(f.motivoRechazo()))
                .toList());
    }
}
