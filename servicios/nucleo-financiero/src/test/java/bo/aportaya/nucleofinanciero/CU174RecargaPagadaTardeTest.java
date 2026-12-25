package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-174 · quien pago una recarga vencida recibe su saldo; lo que no se puede sumar queda registrado con su asiento. */
class CU174RecargaPagadaTardeTest extends BaseDeRecargaSinAcreditar {

    @Test
    @DisplayName(
            "Dada una recarga vencida que la persona sí pagó · Cuando el sistema le vuelve a preguntar al banco · Entonces el saldo le llega una sola vez, con la fecha y los topes del día en que pagó")
    void laVencidaPagadaSeAcredita() {
        UUID orden = vencida("250.00", Duration.ofHours(30));
        assertThat(estado(orden)).isEqualTo("EXPIRADA");
        OffsetDateTime pago = ahora().minusHours(29);
        cobrada(orden, "250.00", pago);

        var corrida = consulta().consultar(sistema, 10);
        flujo.confirmar(orden, sistema);

        assertThat(corrida.acreditadas()).isEqualTo(1);
        assertThat(saldo()).isEqualTo(250);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
        assertThat(registrado(orden)).isEmpty();
        assertThat(dsl.fetchValue(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ? AND ocurrida_en = ?::timestamptz AND registrada_en > ?::timestamptz",
                        orden,
                        pago,
                        pago.plusHours(28)))
                .as("ocurrio cuando pago, se registro ahora")
                .isEqualTo(1L);
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.consumo_limite
                         WHERE cuenta_billetera_id = ? AND monto_acumulado = 250 AND ?::timestamptz BETWEEN ventana_inicio AND ventana_fin""",
                        cuenta,
                        pago))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza contar el pago en el tope de hoy: cuenta en el del dia en que la persona pago")
    void elTopeEsElDelDiaDelPago() {
        dslFixtura.execute("DELETE FROM catalogo.limite_operativo_billetera");
        fixtura.limite("RECARGA", "ESTANDAR", "DIA", new BigDecimal("300.00"), null);
        UUID ayer = vencida("300.00", Duration.ofHours(48));
        cobrada(ayer, "300.00", ahora().minusHours(47));
        consulta().consultar(sistema, 10);

        UUID hoy = pedir("300.00");
        cobrada(hoy, "300.00", ahora());
        flujo.confirmar(hoy, titular);

        assertThat(saldo()).as("dos dias distintos, dos topes").isEqualTo(600);
    }

    @Test
    @DisplayName("concurrencia: tres replicas a la vez preguntan una sola vez por la orden y acreditan un solo pago")
    void tresReplicas() throws Exception {
        UUID orden = vencida("120.00", Duration.ofHours(2));
        cobrada(orden, "120.00", ahora().minusHours(1));
        var pool = Executors.newFixedThreadPool(3);
        try {
            List<Future<Integer>> corridas = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                corridas.add(pool.submit(() -> consulta().consultar(sistema, 10).acreditadas()));
            }
            int total = 0;
            for (var c : corridas) {
                total += c.get();
            }
            assertThat(total).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(preguntas.get()).isEqualTo(1);
        assertThat(saldo()).isEqualTo(120);
    }

    @Test
    @DisplayName(
            "Dada una recarga vencida que nadie pagó · Cuando pasan las 72 horas · Entonces el sistema deja de preguntar")
    void preguntaCadaQuinceMinutosHastaLas72Horas() {
        UUID orden = vencida("90.00", Duration.ofHours(1));

        assertThat(consulta().consultar(sistema, 10).consultadas()).isEqualTo(1);
        assertThat(consulta().consultar(sistema, 10).consultadas())
                .as("todavia no pasaron 15 minutos")
                .isZero();

        mover(orden, Duration.ofHours(71).plusMinutes(59), Duration.ofMinutes(16));
        assertThat(consulta().consultar(sistema, 10).consultadas()).isEqualTo(1);

        mover(orden, Duration.ofHours(72).plusMinutes(1), Duration.ofMinutes(16));
        assertThat(consulta().consultar(sistema, 10).consultadas()).isZero();
        assertThat(estado(orden)).isEqualTo("EXPIRADA");
        assertThat(saldo()).isZero();
    }

    private void mover(UUID orden, Duration vencioHace, Duration preguntadaHace) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET expira_en = ?::timestamptz, ultima_consulta_en = ?::timestamptz WHERE id = ?",
                ahora().minus(vencioHace),
                ahora().minus(preguntadaHace),
                orden);
    }

    @ParameterizedTest(
            name =
                    "Dada una recarga pagada que supera un tope, por otro importe, o de una orden cerrada · Cuando el banco la confirma, una o más veces · Entonces queda una sola fila con su motivo y su asiento, y el saldo no cambia [{0}]")
    @CsvSource({
        "LIMITE_SUPERADO, 200.00",
        "IMPORTE_DISTINTO, 150.00",
        "ORDEN_CERRADA, 200.00",
        "BILLETERA_NO_OPERATIVA, 200.00"
    })
    @DisplayName(
            "Dada una recarga pagada que supera un tope, por otro importe, o de una orden cerrada · Cuando el banco la confirma, una o más veces · Entonces queda una sola fila con su motivo y su asiento, y el saldo no cambia")
    void loQueNoSePuedeQuedaRegistrado(String motivo, String cobrado) {
        UUID orden = vencida("200.00", Duration.ofHours(3));
        switch (motivo) {
            case "LIMITE_SUPERADO" ->
                dslFixtura.execute("UPDATE catalogo.limite_operativo_billetera SET monto_maximo = 100");
            case "ORDEN_CERRADA" ->
                dslFixtura.execute(
                        "UPDATE nucleo_financiero.orden_recarga SET estado = 'RECHAZADA' WHERE id = ?", orden);
            case "BILLETERA_NO_OPERATIVA" ->
                dslFixtura.execute(
                        "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'EN_CIERRE' WHERE id = ?", cuenta);
            default -> {}
        }
        cobrada(orden, cobrado, ahora().minusHours(2));
        BigDecimal antes = porAplicar();

        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> flujo.confirmar(orden, sistema)).isInstanceOf(ErrorDeNegocio.class);
        }

        assertThat(registrado(orden)).isEqualTo(motivo + "|" + cobrado + "|PENDIENTE");
        assertThat(porAplicar().subtract(antes)).isEqualByComparingTo(cobrado);
        assertThat(saldo()).isZero();
        assertThat(avisosSinAcreditar(orden))
                .as("la persona se entera una vez, aunque el banco lo repita")
                .isEqualTo(titular.usuarioId() + "|" + cobrado + "|BOB");
        assertThat(consulta().consultar(sistema, 10).consultadas())
                .as("lo que espera a Tesoreria no se vuelve a preguntar")
                .isZero();
    }

    @Test
    @DisplayName("rechaza perder el segundo pago de una recarga ya acreditada: queda registrado y no se suma")
    void segundoPago() {
        UUID orden = pedir("80.00");
        cobrada(orden, "80.00", ahora());
        flujo.confirmar(orden, titular);
        cobrada(orden, "80.00", ahora());

        assertThatThrownBy(() -> flujo.confirmar(orden, sistema)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(registrado(orden)).isEqualTo("SEGUNDO_PAGO|80.00|PENDIENTE");
        assertThat(avisosSinAcreditar(orden)).isEqualTo(titular.usuarioId() + "|80.00|BOB");
        assertThat(saldo()).isEqualTo(80);
    }

    @Test
    @DisplayName("rechaza contar dos veces el mismo cobro del banco en dos ordenes")
    void elMismoCobroEnOtraOrden() {
        UUID primera = pedir("70.00");
        UUID cobro = cobrada(primera, "70.00", ahora());
        flujo.confirmar(primera, titular);
        UUID otra = vencida("70.00", Duration.ofHours(1));
        banco.put(
                otra,
                new bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion(
                        otra, cobro, banco.get(primera).monto(), "CONFIRMADO", ahora()));

        assertThatThrownBy(() -> flujo.confirmar(otra, sistema)).isInstanceOf(ErrorDeNegocio.class);

        assertThat(registrado(otra)).isEmpty();
        assertThat(saldo()).isEqualTo(70);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.discrepancia_proveedor WHERE referencia_id = ?", otra))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza decirle «vencio» a quien pago: la que espera a Tesoreria no pasa a vencida")
    void laCobradaNoVence() {
        UUID orden = pedir("200.00");
        dslFixtura.execute("UPDATE catalogo.limite_operativo_billetera SET monto_maximo = 100");
        cobrada(orden, "200.00", ahora());
        assertThatThrownBy(() -> flujo.confirmar(orden, titular))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Recibimos el pago");

        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET expira_en = now() - interval '1 minute' WHERE id = ?",
                orden);
        vencida("10.00", Duration.ofHours(1));

        assertThat(estado(orden)).isEqualTo("PENDIENTE");
    }
}
