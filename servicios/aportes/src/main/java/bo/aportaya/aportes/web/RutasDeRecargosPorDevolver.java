package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.DevolverRecargoPorDescargo;
import bo.aportaya.aportes.dominio.RecargoImprocedente;
import bo.aportaya.aportes.web.generado.modelo.DevolucionPedida;
import bo.aportaya.aportes.web.generado.modelo.RecargoPorDevolver;
import bo.aportaya.aportes.web.generado.modelo.RecargosPorDevolver;
import bo.aportaya.aportes.web.generado.modelo.SalidaReembolso;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-19 · los recargos pagados que no correspondian (CU-25): Tesoreria pide la devolucion y la aprueba otra persona. */
abstract class RutasDeRecargosPorDevolver extends RutasDePagosSinAplicar {

    private SesionDeLaPeticion sesionDeQuienPide;
    private CuatroOjos quienPide;
    private ObjectProvider<DevolverRecargoPorDescargo> recargos;

    /** Por setter: el constructor de {@link PagosController} no cambia y Spring lo inyecta antes de atender. */
    @Autowired
    void conRecargosPorDevolver(
            SesionDeLaPeticion sesion,
            CuatroOjos cuatroOjos,
            ObjectProvider<DevolverRecargoPorDescargo> recargosPorDevolver) {
        this.sesionDeQuienPide = sesion;
        this.quienPide = cuatroOjos;
        this.recargos = recargosPorDevolver;
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<RecargosPorDevolver> listarRecargosPorDevolver(UUID despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-19", "pagos/recargos-por-devolver");
        var salida = new RecargosPorDevolver();
        salida.setItems(
                recargos.getObject().listar(Optional.ofNullable(despuesDe), limite, sesionDeQuienPide.actual()).stream()
                        .map(this::aWeb)
                        .toList());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<SalidaReembolso> pedirDevolucionDeRecargo(UUID idempotencyKey, UUID pagoId) {
        Traza.marcarCasoDeUso("CU-19", pagoId.toString());
        quienPide.actor();
        var salida = recargos.getObject().pedir(pagoId, idempotencyKey, sesionDeQuienPide.actual());
        var respuesta = new SalidaReembolso();
        respuesta.setReembolsoId(salida.reembolsoId());
        respuesta.setEstado(SalidaReembolso.EstadoEnum.fromValue(salida.estado()));
        respuesta.setDisponibleRestante(MapeoDeAportes.dinero(salida.disponibleRestante()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    private RecargoPorDevolver aWeb(RecargoImprocedente p) {
        var salida = new RecargoPorDevolver(
                p.pagoId(),
                p.recargoId(),
                p.grupoId(),
                MapeoDeAportes.dinero(p.monto()),
                p.pagadoEn(),
                recargos.getObject().sePuedePedir(p));
        p.pedido()
                .map(d -> new DevolucionPedida(d.reembolsoId(), d.pedidoPor(), d.pedidoEn()))
                .ifPresent(salida::setPedida);
        return salida;
    }
}
