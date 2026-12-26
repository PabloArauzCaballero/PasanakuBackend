package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-41 · Lo que la base rechaza de una medicion segun la cotizacion que dice haber usado. */
class CU41RechazosDeCotizacionTest extends BaseDeCumplimiento {

    @Test
    @DisplayName(
            "rechaza por R-UIF-22 una medicion en bolivianos que no dice que cotizacion uso, o que usa una posterior")
    void rechazaMedicionSinCotizacion() {
        String medicion =
                """
                INSERT INTO cumplimiento.operacion_evaluada_uif
                    (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                     tipo_cambio_aplicado, cotizacion_id, cotizacion_fecha, cotizacion_fuente, monto_equivalente_usd,
                     fecha_operacion, ocurrida_en, estado, evaluada_en)
                VALUES (gen_random_uuid(), 1, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 696, 'BOB', 6.96, ?::uuid, ?::date, ?, 100,
                        DATE '2026-11-10', now(), 'EVALUADA', now())
                """;
        assertThat(rechazaLaBase(medicion, null, "2026-11-10", "BCB")).contains("ck_opevaluif_con_cotizacion");
        assertThat(rechazaLaBase(medicion, UUID.randomUUID(), null, null)).contains("ck_opevaluif_con_cotizacion");
        assertThat(rechazaLaBase(medicion, UUID.randomUUID(), "2026-11-11", "BCB"))
                .contains("ck_opevaluif_con_cotizacion");
        assertThat(rechazaLaBase(medicion, UUID.randomUUID(), "2026-11-10", "OTRA"))
                .contains("ck_opevaluif_con_cotizacion");
    }

    @Test
    @DisplayName("rechaza por R-UIF-23 una correccion con la misma cotizacion, y guardar dos veces la misma correccion")
    void rechazaCorreccionRepetida() {
        String correccion =
                """
                INSERT INTO cumplimiento.medicion_corregida_uif
                    (transaccion_id, cotizacion_anterior_id, usuario_id, cambio_anterior, usd_anterior, medida_anterior_en,
                     cotizacion_nueva_id, cambio_nuevo, usd_nuevo, corregida_en)
                VALUES (?, ?, gen_random_uuid(), 0.7, 1000, now(), ?, 7, 100, now())
                """;
        UUID operacion = UUID.randomUUID();
        UUID vieja = UUID.randomUUID();
        assertThat(rechazaLaBase(correccion, operacion, vieja, vieja)).contains("ck_medcorr_otra_cotizacion");
        dslFixtura.execute(correccion, operacion, vieja, UUID.randomUUID());
        assertThat(rechazaLaBase(correccion, operacion, vieja, UUID.randomUUID()))
                .contains("medicion_corregida_uif");
    }
}
