package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.Espera;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/**
 * Condicion 250 · la aplicacion levantada, con el rol real de la base, suelta lo vencido **sin que esta prueba llame a nada**. Si
 * alguien saca el trabajo programado, falla: el metodo existia hacia meses y sus pruebas lo llamaban a mano.
 */
@TestPropertySource(properties = "aportaya.retencion.vencimiento.cron=* * * * * *")
@DirtiesContext
class CU13VencenSolasTest extends BaseConRolReal {

    @Autowired
    private MeterRegistry metricas;

    private String estadoDe(UUID retencion) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencion)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "Dada una retención vencida y no ejecutada · Cuando corre el proceso diario · Entonces queda LIBERADA y el saldo vuelve a disponible")
    void sinLlamarANadie() {
        UUID vencida = UUID.randomUUID();
        UUID enElMargen = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo (id, cuenta_billetera_id, motivo, referencia_tipo, referencia_id, monto, estado, expira_en)
                VALUES (?, ?, 'COMPRA_A_ALIADO', 'COMPRA_A_ALIADO', gen_random_uuid(), 80.00, 'VIGENTE', now() - interval '25 hours'),
                       (?, ?, 'COMPRA_A_ALIADO', 'COMPRA_A_ALIADO', gen_random_uuid(), 30.00, 'VIGENTE', now() - interval '23 hours')
                """,
                vencida,
                billetera,
                enElMargen,
                billetera);

        Espera.hasta(
                Duration.ofSeconds(20),
                Duration.ofMillis(200),
                "que alguien suelte la retencion vencida",
                () -> "LIBERADA".equals(estadoDe(vencida)));

        assertThat(estadoDe(enElMargen)).isEqualTo("VIGENTE");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT saldo_disponible::text FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                                billetera)
                        .get(0, String.class))
                .isEqualTo("970.00");
        assertThat(metricas.get("retenciones_vencidas_ultima_corrida").gauge().value())
                .isGreaterThan(Instant.now().minusSeconds(60).getEpochSecond());
        assertThat(metricas.get("retenciones_vencidas_sin_liberar").gauge().value())
                .isZero();
    }
}
