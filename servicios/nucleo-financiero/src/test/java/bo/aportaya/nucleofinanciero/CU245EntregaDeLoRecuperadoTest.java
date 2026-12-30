package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.EntregaDeLoRecuperado;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** CU-245 · lo recuperado entra al saldo de quien lo esperaba. Importes sinteticos. */
@TestPropertySource(properties = "RESTITUCION_DEVOLVER_HABILITADO=true")
class CU245EntregaDeLoRecuperadoTest extends BaseDeRestituciones {

    @AfterEach
    void borrarLoEntregado() {
        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.movimiento_billetera m USING nucleo_financiero.transaccion_billetera t
                 WHERE t.id = m.transaccion_id AND t.clave_idempotencia LIKE 'restitucion-entrega:%'""");
        sinDisparadores(
                "DELETE FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia LIKE 'restitucion-entrega:%'");
    }

    private int entregas() {
        return contar(
                """
                SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera t
                  JOIN nucleo_financiero.acto_de_restitucion a ON a.id = t.origen_id
                 WHERE a.reverso_transaccion_id = ?""",
                reverso);
    }

    @Test
    @DisplayName(
            "Dado un pago recuperado y la entrega encendida · Cuando otra persona lo autoriza, y se repite la autorización · Entonces entra una sola vez al saldo de quien lo esperaba, con un asiento que cuadra")
    void unaSolaVezYCuadrando() {
        // La recarga del caso no la esperaba nadie de adentro: se le agrega la pata de quien mando la plata.
        // Con saldo real: el libro recalcula el disponible y sin el quedaria negativo (R-BIL-02).
        UUID esperaba = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("100.00"));
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.movimiento_billetera
                    (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto, saldo_disponible_posterior,
                     saldo_retenido_posterior, glosa, registrado_en)
                VALUES (gen_random_uuid(), ?, ?, 2, 'DEBITO', 100.00, 0, 0, 'Prueba del libro', now())
                """,
                original,
                esperaba);
        String acto = pedido(cobro("PAGO", "30.00", "deposito G-" + UUID.randomUUID()));

        var primera = autorizarActo(autoriza, acto);
        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(200);
        assertThat(autorizarActo(autoriza, acto).estado()).isNotEqualTo(200);

        assertThat(entregas()).isEqualTo(1);
        Asentado.exigir(
                dslFixtura,
                dslFixtura
                        .fetchOne(
                                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?",
                                "restitucion-entrega:" + acto)
                        .get(0, UUID.class));
        var cuadre = dslFixtura.fetchOne(
                """
                SELECT sum(m.debe), sum(m.haber)
                  FROM nucleo_financiero.transaccion_billetera t
                  JOIN nucleo_financiero.acto_de_restitucion a ON a.id = t.origen_id
                  JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = t.asiento_contable_id
                 WHERE a.reverso_transaccion_id = ?""",
                reverso);
        assertThat(cuadre.get(0, BigDecimal.class)).isEqualByComparingTo("30.00");
        assertThat(cuadre.get(1, BigDecimal.class)).isEqualByComparingTo("30.00");
    }

    @Test
    @DisplayName(
            "Dado la entrega encendida y una cuenta contable sin definir · Cuando arranca el servicio · Entonces no arranca")
    void sinCuentasNoArranca() {
        assertThatThrownBy(() -> new EntregaDeLoRecuperado(
                        true, UUID.randomUUID(), (logica, moneda) -> Optional.empty(), null, null, null, null, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RESTITUCION_COBRADA");
    }
}
