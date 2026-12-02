package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.StepUpDeAprobacion;
import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * DOBLE DECLARADO (regla 65) del step-up del aprobador para las pruebas heredadas que NO prueban el step-up: trata la
 * firma como ya confirmada, sin validar ni consumir. Antes corrian en una convivencia sin fin (9999-12-31): una prueba
 * atada a la fecha de hoy se romperia sola el dia del corte. El step-up real se prueba en
 * {@code CU11AprobacionStepUpTest}.
 */
final class StepUpYaConfirmado extends StepUpDeAprobacion {

    StepUpYaConfirmado() {
        super(
                (usuario, factor, atadura) -> Optional.empty(),
                new EvidenciaMfaConsumidaRepositorio(),
                "2026-12-15T00:00:00Z");
    }

    @Override
    public void exigir(
            DSLContext dsl,
            ContextoSesion ctx,
            UUID ordenId,
            boolean autorizar,
            Dinero monto,
            String evidencia,
            OffsetDateTime ahora) {
        // confirmada: el doble no la valida ni la consume
    }
}
