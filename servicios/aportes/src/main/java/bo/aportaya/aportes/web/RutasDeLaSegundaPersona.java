package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.CU99ActivarProveedor;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.web.generado.PagosApi;
import bo.aportaya.aportes.web.generado.modelo.EntradaRechazo;
import bo.aportaya.aportes.web.generado.modelo.EntradaRechazoDeProveedor;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeProveedoresPorActivar;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsosPendientes;
import bo.aportaya.aportes.web.generado.modelo.SalidaProveedor;
import bo.aportaya.plataforma.web.CursorDePagina;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** Lo que espera a una segunda persona en {@code /pagos}: el alta de un proveedor (CU-99) y un reembolso (CU-19). */
abstract class RutasDeLaSegundaPersona implements PagosApi {

    private static final String AUTORIZA = "REVERSO_AUTORIZAR";

    private final CU99ActivarProveedor activacion;
    private final SesionDeLaPeticion sesion;
    private ObjectProvider<ReembolsosPendientes> pendientes;
    private ObjectProvider<CU19RechazarReembolso> rechazo;

    RutasDeLaSegundaPersona(CU99ActivarProveedor activacion, SesionDeLaPeticion sesion) {
        this.activacion = activacion;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_ACTIVAR")
    public ResponseEntity<SalidaProveedor> activarProveedorDePago(UUID idempotencyKey, UUID proveedorId) {
        Traza.marcarCasoDeUso("CU-99", proveedorId.toString());
        return ResponseEntity.ok(proveedor(activacion.activar(proveedorId, sesion.actual())));
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_ACTIVAR")
    public ResponseEntity<SalidaProveedor> rechazarProveedorDePago(
            UUID idempotencyKey, UUID proveedorId, EntradaRechazoDeProveedor cuerpo) {
        Traza.marcarCasoDeUso("CU-99", proveedorId.toString());
        return ResponseEntity.ok(proveedor(activacion.rechazar(proveedorId, cuerpo.getMotivo(), sesion.actual())));
    }

    @Override
    @Permiso("PROVEEDOR_PAGO_ACTIVAR")
    public ResponseEntity<PaginaDeProveedoresPorActivar> listarProveedoresPorActivar(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        var cursor = new CursorDePagina(despuesDe, despuesDeId);
        var ctx = sesion.actual();
        var filas = activacion.pendientes(cursor.fecha(), cursor.id(), limite + 1, ctx);
        return ResponseEntity.ok(MapeoDeProveedoresPorActivar.pagina(filas, limite, ctx.usuarioId()));
    }

    static SalidaProveedor proveedor(CU99EnrutarProveedor.SalidaAlta salida) {
        var respuesta = new SalidaProveedor();
        respuesta.setProveedorId(salida.proveedorId());
        respuesta.setCodigo(salida.codigo());
        respuesta.setActivo(salida.activo());
        return respuesta;
    }

    /** Por setter: las pruebas del resto de las rutas no los necesitan. */
    @Autowired
    void conPendientes(ObjectProvider<ReembolsosPendientes> pendientes, ObjectProvider<CU19RechazarReembolso> rechazo) {
        this.pendientes = pendientes;
        this.rechazo = rechazo;
    }

    /** Quien lo pidio es un participante: entra por la alternativa y solo retira el suyo. */
    @Override
    @Permiso("REVERSO_AUTORIZAR")
    @PermisoAlternativo("BILLETERA_OPERAR")
    public ResponseEntity<Void> rechazarReembolso(UUID reembolsoId, EntradaRechazo cuerpo) {
        Traza.marcarCasoDeUso("CU-19", reembolsoId.toString());
        var ctx = sesion.actual();
        boolean delCargo = sesion.permisos().contains(AUTORIZA) || AUTORIZA.equals(ctx.rol());
        rechazo.getObject().rechazar(reembolsoId, cuerpo.getMotivo(), delCargo, ctx);
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<PaginaDeReembolsosPendientes> listarReembolsosPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-19", "pendientes");
        // Un cursor a medias es entrada mal formada (400 AP-VAL-02), no una regla del caso de uso.
        if ((despuesDe == null) != (despuesDeId == null)) {
            throw new jakarta.validation.ConstraintViolationException("cursor a medias", java.util.Set.of());
        }
        return ResponseEntity.ok(MapeoDeReembolsosPendientes.pagina(
                pendientes.getObject().listar(despuesDe, despuesDeId, limite, sesion.actual())));
    }
}
