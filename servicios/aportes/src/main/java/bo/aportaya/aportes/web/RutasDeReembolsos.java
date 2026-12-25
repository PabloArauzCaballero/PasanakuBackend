package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU19RechazarReembolso;
import bo.aportaya.aportes.aplicacion.ListarReembolsos;
import bo.aportaya.aportes.aplicacion.ReembolsosPendientes;
import bo.aportaya.aportes.web.generado.PagosApi;
import bo.aportaya.aportes.web.generado.modelo.EntradaRechazo;
import bo.aportaya.aportes.web.generado.modelo.EstadoDeReembolso;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsos;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeReembolsosPendientes;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-19 · consultar y rechazar reembolsos, aparte de {@link PagosController} por tamano (regla del barrido: 300 lineas). Pedirlos y
 * aprobarlos sigue alla.
 */
abstract class RutasDeReembolsos implements PagosApi {

    private static final String AUTORIZA = "REVERSO_AUTORIZAR";

    private SesionDeLaPeticion sesionDeReembolsos;
    private ObjectProvider<ReembolsosPendientes> pendientes;
    private ObjectProvider<CU19RechazarReembolso> rechazo;
    private ObjectProvider<ListarReembolsos> reembolsos;

    /** Por setter: el constructor no cambia. */
    @Autowired
    void conReembolsos(
            SesionDeLaPeticion sesion,
            ObjectProvider<ReembolsosPendientes> pendientes,
            ObjectProvider<CU19RechazarReembolso> rechazo,
            ObjectProvider<ListarReembolsos> reembolsos) {
        this.sesionDeReembolsos = sesion;
        this.pendientes = pendientes;
        this.rechazo = rechazo;
        this.reembolsos = reembolsos;
    }

    @Override
    @Permiso("CONTABILIDAD_LIBRO_LEER")
    public ResponseEntity<PaginaDeReembolsos> listarReembolsos(
            EstadoDeReembolso estado, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-19", "reembolsos");
        exigirCursorEntero(antesDe, antesDeId);
        return ResponseEntity.ok(MapeoDeReembolsos.pagina(reembolsos
                .getObject()
                .listar(
                        estado == null ? null : estado.getValue(),
                        antesDe,
                        antesDeId,
                        limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDeReembolsos.actual())));
    }

    /** Un cursor a medias es entrada mal formada (400 AP-VAL-02), no una regla del caso de uso. */
    private static void exigirCursorEntero(OffsetDateTime fecha, UUID id) {
        if ((fecha == null) != (id == null)) {
            throw new jakarta.validation.ConstraintViolationException("cursor a medias", java.util.Set.of());
        }
    }

    /** Quien lo pidio es un participante: entra por la alternativa y solo retira el suyo. */
    @Override
    @Permiso("REVERSO_AUTORIZAR")
    @PermisoAlternativo("BILLETERA_OPERAR")
    public ResponseEntity<Void> rechazarReembolso(UUID reembolsoId, EntradaRechazo cuerpo) {
        Traza.marcarCasoDeUso("CU-19", reembolsoId.toString());
        var ctx = sesionDeReembolsos.actual();
        boolean delCargo = sesionDeReembolsos.permisos().contains(AUTORIZA) || AUTORIZA.equals(ctx.rol());
        rechazo.getObject().rechazar(reembolsoId, cuerpo.getMotivo(), delCargo, ctx);
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("REVERSO_AUTORIZAR")
    public ResponseEntity<PaginaDeReembolsosPendientes> listarReembolsosPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-19", "pendientes");
        exigirCursorEntero(despuesDe, despuesDeId);
        return ResponseEntity.ok(MapeoDeReembolsosPendientes.pagina(
                pendientes.getObject().listar(despuesDe, despuesDeId, limite, sesionDeReembolsos.actual())));
    }
}
