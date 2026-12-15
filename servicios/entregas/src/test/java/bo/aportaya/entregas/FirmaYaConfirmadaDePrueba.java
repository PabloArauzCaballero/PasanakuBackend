package bo.aportaya.entregas;

import bo.aportaya.entregas.aplicacion.ExigenciaDeStepUp;
import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Doble declarado: los escenarios heredados de pago/anulación parten de una firma ya confirmada.
 * Reemplaza ambas entradas del guard para que esos escenarios no dependan del día de ejecución.
 * Las pruebas CU22StepUp*, CU28StepUp* y CU28AnulacionStepUp* usan el validador real.
 */
final class FirmaYaConfirmadaDePrueba extends ExigenciaDeStepUp {
    FirmaYaConfirmadaDePrueba() {
        super(
                (actor, evidencia, atadura) -> Optional.empty(),
                new EvidenciaStepUpRepositorio(),
                "2020-01-01T00:00:00Z");
    }

    @Override
    public void exigir(
            DSLContext dsl,
            ContextoSesion ctx,
            UUID entregaId,
            Dinero monto,
            String evidencia,
            Acto acto,
            OffsetDateTime ahora) {
        // El escenario parte de una firma confirmada; el doble no valida ni consume evidencia.
    }

    @Override
    public void exigirAtada(
            DSLContext dsl,
            ContextoSesion ctx,
            UUID entregaId,
            UUID recurso,
            Dinero monto,
            String evidencia,
            Acto acto,
            OffsetDateTime ahora) {
        // Anular usa esta entrada desde REV-13 B6; requiere el mismo doble explícito.
    }
}
