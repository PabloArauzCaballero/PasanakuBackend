package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.ConsultarEstadoDeLaMensajeria;
import bo.aportaya.notificaciones.aplicacion.ConsultarOperacionDeProveedores;
import bo.aportaya.notificaciones.aplicacion.DarDeAltaProveedorDeMensajeria;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores;
import bo.aportaya.notificaciones.aplicacion.RevisarPlantillas;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.web.generado.NotificacionesApi;
import bo.aportaya.notificaciones.web.generado.modelo.CambioDeProveedor;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaAprobacionDeCambio;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaCambioDeProveedor;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaPlantillaNueva;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaProveedorDeMensajeria;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaRechazoDeCambio;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaRechazoDeVersion;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaVersionDePlantilla;
import bo.aportaya.notificaciones.web.generado.modelo.EstadoDeLaMensajeria;
import bo.aportaya.notificaciones.web.generado.modelo.OperacionDeProveedores;
import bo.aportaya.notificaciones.web.generado.modelo.ProveedorDeMensajeriaResumen;
import bo.aportaya.notificaciones.web.generado.modelo.VersionDePlantillaDetalle;
import bo.aportaya.notificaciones.web.generado.modelo.VersionPropuesta;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * L11 (2026-12-12) · Plantillas under four-eyes review, the state of the messaging platform and the provider
 * registration. Translate and delegate.
 *
 * <p>Abstract class and not another {@code @RestController}: the generator puts every {@code /notificaciones} route in
 * {@code NotificacionesApi}, and two controllers implementing it would register each mapping twice.
 * {@link NotificacionesController} extends it (same pattern as {@code ListadosDeErpController}). The name ends in
 * {@code Controller} because {@code scripts/generar_postman.py} reads the {@code @Permiso} of those files.
 *
 * <p>Writing needs its own permission ({@code PLANTILLA_MENSAJE_*}, {@code PROVEEDOR_MENSAJERIA_*}), seeded to
 * {@code ADMIN_PLATAFORMA}. Holding it does not let anyone approve their own proposal: that is checked in the write
 * itself ({@link RevisarPlantillas}).
 */
abstract class PlantillasYProveedoresController implements NotificacionesApi {

    private final RevisarPlantillas revision;
    private final ConsultarEstadoDeLaMensajeria estado;
    private final DarDeAltaProveedorDeMensajeria alta;
    private final ConsultarOperacionDeProveedores operacion;
    private final GobernarProveedores gobierno;
    private final SesionDeLaPeticion sesion;

    protected PlantillasYProveedoresController(
            RevisarPlantillas revision,
            ConsultarEstadoDeLaMensajeria estado,
            DarDeAltaProveedorDeMensajeria alta,
            ConsultarOperacionDeProveedores operacion,
            GobernarProveedores gobierno,
            SesionDeLaPeticion sesion) {
        this.revision = revision;
        this.estado = estado;
        this.alta = alta;
        this.operacion = operacion;
        this.gobierno = gobierno;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PLANTILLA_MENSAJE_PROPONER")
    public ResponseEntity<VersionPropuesta> proponerPlantilla(UUID idempotencyKey, EntradaPlantillaNueva e) {
        Traza.marcarCasoDeUso("CU-80", "proponer-plantilla");
        var nueva = new RevisarPlantillas.PlantillaNueva(
                e.getCodigo(),
                e.getEvento(),
                e.getCanal().getValue(),
                e.getDescripcion().strip(),
                e.getCategoriaProveedor().getValue(),
                MapeoDePlantillas.texto(e.getVersion()));
        var propuesta = revision.proponerPlantilla(nueva, idempotencyKey, sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDePlantillas.propuesta(propuesta));
    }

    @Override
    @Permiso("PLANTILLA_MENSAJE_PROPONER")
    public ResponseEntity<VersionPropuesta> proponerVersionDePlantilla(
            UUID idempotencyKey, UUID plantillaId, EntradaVersionDePlantilla e) {
        Traza.marcarCasoDeUso("CU-80", "proponer-version");
        var propuesta =
                revision.proponerVersion(plantillaId, MapeoDePlantillas.texto(e), idempotencyKey, sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDePlantillas.propuesta(propuesta));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo("LECTURA_GENERAL")
    public ResponseEntity<VersionDePlantillaDetalle> verVersionDePlantilla(UUID versionId) {
        Traza.marcarCasoDeUso("CU-80", "ver-version");
        var ctx = sesion.actual();
        return ResponseEntity.ok(MapeoDePlantillas.detalle(revision.ver(versionId, ctx), ctx.usuarioId()));
    }

    @Override
    @Permiso("PLANTILLA_MENSAJE_DECIDIR")
    public ResponseEntity<VersionDePlantillaDetalle> aprobarVersionDePlantilla(UUID versionId) {
        Traza.marcarCasoDeUso("CU-80", "aprobar-version");
        var ctx = sesion.actual();
        return ResponseEntity.ok(MapeoDePlantillas.detalle(revision.aprobar(versionId, ctx), ctx.usuarioId()));
    }

    @Override
    @Permiso("PLANTILLA_MENSAJE_DECIDIR")
    public ResponseEntity<VersionDePlantillaDetalle> rechazarVersionDePlantilla(
            UUID versionId, EntradaRechazoDeVersion e) {
        Traza.marcarCasoDeUso("CU-80", "rechazar-version");
        var ctx = sesion.actual();
        var detalle = revision.rechazar(versionId, e.getMotivo(), ctx);
        return ResponseEntity.ok(MapeoDePlantillas.detalle(detalle, ctx.usuarioId()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"TABLERO_SISTEMAS_VER", "LECTURA_GENERAL"})
    public ResponseEntity<EstadoDeLaMensajeria> consultarEstadoDeLaMensajeria() {
        Traza.marcarCasoDeUso("CU-83", "estado-de-la-mensajeria");
        var e = estado.consultar(sesion.actual());
        return ResponseEntity.ok(new EstadoDeLaMensajeria(
                e.despachoHabilitado(),
                e.canales().stream().map(MapeoDePlantillas::canal).toList()));
    }

    @Override
    @Permiso("PROVEEDOR_MENSAJERIA_PROPONER")
    public ResponseEntity<ProveedorDeMensajeriaResumen> darDeAltaProveedorDeMensajeria(
            UUID idempotencyKey, EntradaProveedorDeMensajeria e) {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "notificaciones/proveedores/alta");
        var creado = alta.darDeAlta(
                new DarDeAltaProveedorDeMensajeria.Alta(
                        e.getCodigo(),
                        e.getNombre(),
                        e.getCanales().stream().map(c -> c.getValue()).toList(),
                        e.getUrlBase(),
                        e.getReferenciaCredenciales(),
                        e.getLimiteMensajesPorSegundo(),
                        e.getPrioridad()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDePlantillas.proveedor(creado));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"TABLERO_SISTEMAS_VER", "LECTURA_GENERAL"})
    public ResponseEntity<OperacionDeProveedores> consultarOperacionDeProveedores() {
        Traza.marcarCasoDeUso("CU-83", "operacion-de-proveedores");
        return ResponseEntity.ok(MapeoDeProveedores.operacion(operacion.consultar(sesion.actual())));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"TABLERO_SISTEMAS_VER", "LECTURA_GENERAL"})
    public ResponseEntity<List<CambioDeProveedor>> listarCambiosDeProveedor(Integer limite) {
        Traza.marcarCasoDeUso("CU-83", "cambios-de-proveedor");
        var ctx = sesion.actual();
        return ResponseEntity.ok(gobierno.ultimos(limite, ctx).stream()
                .map(c -> MapeoDeProveedores.cambio(c, ctx.usuarioId()))
                .toList());
    }

    @Override
    @Permiso("PROVEEDOR_MENSAJERIA_PROPONER")
    public ResponseEntity<CambioDeProveedor> proponerCambioDeProveedor(
            UUID idempotencyKey, UUID proveedorId, EntradaCambioDeProveedor e) {
        Traza.marcarCasoDeUso("CU-83", "proponer-cambio-de-proveedor");
        var ctx = sesion.actual();
        var pedido = new GobernarProveedores.Pedido(
                proveedorId,
                Accion.valueOf(e.getAccion().getValue()),
                e.getPrioridad(),
                e.getMotivo(),
                e.getEvidenciaMfa());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(MapeoDeProveedores.cambio(gobierno.proponer(pedido, idempotencyKey, ctx), ctx.usuarioId()));
    }

    @Override
    @Permiso("PROVEEDOR_MENSAJERIA_DECIDIR")
    public ResponseEntity<CambioDeProveedor> aprobarCambioDeProveedor(UUID cambioId, EntradaAprobacionDeCambio e) {
        Traza.marcarCasoDeUso("CU-83", "aprobar-cambio-de-proveedor");
        var ctx = sesion.actual();
        return ResponseEntity.ok(
                MapeoDeProveedores.cambio(gobierno.aprobar(cambioId, e.getEvidenciaMfa(), ctx), ctx.usuarioId()));
    }

    @Override
    @Permiso("PROVEEDOR_MENSAJERIA_DECIDIR")
    public ResponseEntity<CambioDeProveedor> rechazarCambioDeProveedor(UUID cambioId, EntradaRechazoDeCambio e) {
        Traza.marcarCasoDeUso("CU-83", "rechazar-cambio-de-proveedor");
        var ctx = sesion.actual();
        return ResponseEntity.ok(
                MapeoDeProveedores.cambio(gobierno.rechazar(cambioId, e.getMotivo(), ctx), ctx.usuarioId()));
    }
}
