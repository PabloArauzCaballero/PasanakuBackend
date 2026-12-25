package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-10 5a y CU-41 · si una operacion no se puede evaluar, se completa igual y queda la constancia para Cumplimiento. */
class CU41ControlNoFrenaTest extends EscenarioDelUmbral {

    private static final String PENDIENTES = "SELECT count(*)::int FROM aportes.fn_uif_pendientes() p WHERE p = ?";

    /** Un registro que la base no acepta, por una causa cualquiera. */
    private static void romperElControl() {
        dslFixtura.execute(
                """
                ALTER TABLE cumplimiento.registro_operacion_relevante
                  ADD CONSTRAINT ck_solo_para_la_prueba CHECK (false) NOT VALID
                """);
    }

    @AfterEach
    void arreglarElControl() {
        dslFixtura.execute(
                "ALTER TABLE cumplimiento.registro_operacion_relevante DROP CONSTRAINT IF EXISTS ck_solo_para_la_prueba");
        reevaluar();
    }

    private static int reevaluar() {
        return dslFixtura
                .fetchOne("SELECT aportes.fn_uif_reevaluar_pendientes()")
                .get(0, Integer.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "APORTE_A_GRUPO"})
    @DisplayName("con el control roto la operacion se completa, y al arreglarlo su registro aparece una sola vez")
    void seCompletaYSeEvaluaDespues(String tipo) {
        sembrarSaldo(tipo);
        BigDecimal antes = saldo();
        romperElControl();
        UUID operacion = operar(tipo, "1500.00");

        assertThat(saldo().subtract(antes).abs()).isEqualByComparingTo("1500.00");
        assertThat(contar(PENDIENTES, operacion)).isEqualTo(1);
        reevaluar();
        assertThat(contar(PENDIENTES, operacion))
                .as("todavia roto: sigue pendiente")
                .isEqualTo(1);

        dslFixtura.execute(
                "ALTER TABLE cumplimiento.registro_operacion_relevante DROP CONSTRAINT ck_solo_para_la_prueba");
        assertThat(reevaluar()).isPositive();
        assertThat(registrosDeLaPersona()).isEqualTo(1);
        assertThat(contar(PENDIENTES, operacion)).isZero();
        reevaluar();
        assertThat(registrosDeLaPersona()).isEqualTo(1);
    }

    @Test
    @DisplayName("la constancia dice que operacion y un codigo, sin la persona ni el importe")
    void constanciaSinDatos() {
        romperElControl();
        UUID operacion = operar("RECARGA", "1534.00");
        String fila = dslFixtura
                .fetchOne(
                        """
                        SELECT row_to_json(b)::text FROM comun.bitacora_evento b
                         WHERE b.entidad = 'operacion_sin_evaluar' AND b.entidad_id = ?
                        """,
                        operacion)
                .get(0, String.class);
        assertThat(fila).contains("codigo 23514").doesNotContain(persona.toString(), "1534.00", "umbral", "UIF");
    }
}
