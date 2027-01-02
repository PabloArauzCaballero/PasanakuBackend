package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Resultado;
import bo.aportaya.garantia.aplicacion.ReintegrarAlFondo.Vuelta;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-27 criterio 3 · la restriccion se levanta sola al acreditarse el ultimo pago. Datos sinteticos. */
class CU27LevantamientoAlPagarTest extends BaseDePagoDeRestringido {

    @Test
    @DisplayName(
            "Dado un usuario restringido que paga la totalidad de su deuda · Cuando se acredita el último pago · Entonces la lista queda con retirado_en y motivo_retiro en la misma transacción · Y sus restricciones dejan de estar vigentes")
    void criterio3() {
        Puesta p = restringido();

        assertThat(pagar(vuelta(cuotas(p.usuario()).getFirst(), UUID.randomUUID(), "800.00")))
                .isEqualTo(Resultado.ABONADO);

        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.lista_restriccion_interna
                         WHERE id = ? AND retirado_en IS NOT NULL AND retirado_por IS NULL
                           AND motivo_retiro = 'CU-27: se acredito el ultimo pago de la deuda'
                        """,
                        p.restriccionId()))
                .isEqualTo(1);
        assertThat(loQueVe(p.usuario()).vigente()).isFalse();
        assertThat(eventos(p)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento h
                          JOIN garantia.lista_restriccion_interna l ON l.registro_origen_id = h.registro_id
                         WHERE l.id = ? AND h.motivo LIKE 'Se levanto la restriccion.%'
                        """,
                        p.restriccionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un restringido que paga una parte de su deuda · Cuando después completa el saldo y el evento del último pago llega dos veces · Entonces se levanta recién al completar y sale un solo aviso")
    void parcialYDuplicado() {
        Puesta p = restringido();
        Cuota c = cuotas(p.usuario()).getFirst();

        pagar(vuelta(c, UUID.randomUUID(), "300.00"));
        assertThat(sinLevantar(p.restriccionId())).isEqualTo(1);

        Vuelta ultimo = vuelta(c, UUID.randomUUID(), "500.00");
        assertThat(pagar(ultimo)).isEqualTo(Resultado.ABONADO);
        assertThat(pagar(ultimo)).isEqualTo(Resultado.DUPLICADO);

        assertThat(sinLevantar(p.restriccionId())).isZero();
        assertThat(eventos(p)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un restringido con dos deudas vivas · Cuando los dos últimos pagos se acreditan a la vez · Entonces se levanta exactamente una vez")
    void dosPagosALaVez() {
        for (int vez = 0; vez < 10; vez++) {
            Puesta p = conDosDeudas();
            var cuotas = cuotas(p.usuario());
            var uno = vuelta(cuotas.get(0), UUID.randomUUID(), "800.00");
            var dos = vuelta(cuotas.get(1), UUID.randomUUID(), "250.00");

            CompletableFuture.allOf(
                            CompletableFuture.runAsync(() -> pagar(uno)), CompletableFuture.runAsync(() -> pagar(dos)))
                    .join();

            assertThat(sinLevantar(p.restriccionId())).isZero();
            assertThat(eventos(p)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "Dado un restringido con otra deuda viva u otro expediente abierto · Cuando paga una de sus deudas · Entonces sigue restringido")
    void quedaAlgo() {
        Puesta conOtraDeuda = conDosDeudas();
        pagar(vuelta(cuotas(conOtraDeuda.usuario()).getFirst(), UUID.randomUUID(), "800.00"));
        assertThat(sinLevantar(conOtraDeuda.restriccionId())).isEqualTo(1);

        Puesta conOtroExpediente = restringido();
        otroExpedienteAbierto(conOtroExpediente);
        pagar(vuelta(cuotas(conOtroExpediente.usuario()).getFirst(), UUID.randomUUID(), "800.00"));
        assertThat(sinLevantar(conOtroExpediente.restriccionId())).isEqualTo(1);
        assertThat(eventos(conOtroExpediente)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un pago de la deuda revertido · Cuando la reversa llega antes o después del abono · Entonces antes no levanta, y después la deuda vuelve sin restricción nueva")
    void reversas() {
        Puesta antes = restringido();
        UUID revertida = UUID.randomUUID();
        transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), revertida));
        assertThat(pagar(vuelta(cuotas(antes.usuario()).getFirst(), revertida, "800.00")))
                .isEqualTo(Resultado.REVERSADO_ANTES);
        assertThat(sinLevantar(antes.restriccionId())).isEqualTo(1);

        Puesta despues = restringido();
        UUID transaccionId = UUID.randomUUID();
        pagar(vuelta(cuotas(despues.usuario()).getFirst(), transaccionId, "800.00"));
        transaccion.execute(t -> reintegros().reversar(UUID.randomUUID(), UUID.randomUUID(), transaccionId));

        comprobarLoQueQueda(despues);
    }

    private void comprobarLoQueQueda(Puesta p) {
        assertThat(contar(
                        "SELECT count(*)::int FROM garantia.deuda_participante WHERE usuario_id = ? AND saldo_actual = 800",
                        p.usuario()))
                .isEqualTo(1);
        assertThat(sinLevantar(p.restriccionId())).isZero();
        assertThat(eventos(p)).isEqualTo(1);
    }
}
