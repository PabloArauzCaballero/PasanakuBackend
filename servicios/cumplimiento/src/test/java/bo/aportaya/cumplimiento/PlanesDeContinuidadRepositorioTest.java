package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.PlanDeContinuidad;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-56 · elegir el plan que se probo, con el rol real del servicio (RLS forzada). */
class PlanesDeContinuidadRepositorioTest extends EscenarioDeAcciones {

    @Test
    @DisplayName("listarPlanesDeContinuidad: el que vence antes va primero")
    void losQueVencenAntes() {
        for (String dia : List.of("1990-03-02", "1990-03-01")) {
            dslFixtura.execute(
                    """
                    INSERT INTO cumplimiento.plan_continuidad
                        (proceso_critico, rto_minutos, rpo_minutos, estrategia, periodicidad_prueba_meses, vigente_desde, proxima_prueba)
                    VALUES (?, 60, 15, 'Sintetica', 6, '1989-01-01', ?::date)
                    """,
                    "Proceso " + dia,
                    dia);
        }
        List<PlanDeContinuidad> planes = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_cumplimiento");
            return acciones().planesDeContinuidad(operador(fixtura.usuario()));
        });
        dslFixtura.execute("DELETE FROM cumplimiento.plan_continuidad WHERE proceso_critico LIKE 'Proceso 1990-03-0%'");

        assertThat(planes.subList(0, 2))
                .extracting(PlanDeContinuidad::proceso)
                .containsExactly("Proceso 1990-03-01", "Proceso 1990-03-02");
        assertThat(planes.getFirst().rtoMinutos()).isEqualTo(60);
    }
}
