package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.EntregaDeLoRecuperado;
import bo.aportaya.nucleofinanciero.aplicacion.EntregarLoPendiente;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** CU-245 · lo recuperado entra al saldo de quien lo esperaba. Importes sinteticos. */
@TestPropertySource(properties = {"RESTITUCION_DEVOLVER_HABILITADO=true", "RESTITUCION_AVISO_PREVIO_HABILITADO=true"})
class CU245EntregaDeLoRecuperadoTest extends BaseDeRestituciones {

    @Autowired
    private EntregarLoPendiente pendientes;

    @AfterEach
    void borrarLoEntregado() {
        sinDisparadores("DELETE FROM nucleo_financiero.aviso_de_restitucion");
        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.movimiento_billetera m USING nucleo_financiero.transaccion_billetera t
                 WHERE t.id = m.transaccion_id AND t.clave_idempotencia LIKE 'restitucion-entrega:%'""");
        sinDisparadores(
                "DELETE FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia LIKE 'restitucion-entrega:%'");
    }

    /** El pedido, con el aviso al deudor ya guardado y su plazo vencido sin reclamo. */
    private String pedidoYaAvisado() {
        String acto = pedido(cobro("PAGO", "30.00", "deposito G-" + UUID.randomUUID()));
        avisoVencido();
        return acto;
    }

    private void avisoVencido() {
        sinDisparadores(
                """
                UPDATE nucleo_financiero.aviso_de_restitucion
                   SET guardado_en = now() - interval '6 days', fecha_limite = now() - interval '1 day'""");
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
        String acto = pedidoYaAvisado();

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

    private void leSaco(UUID billetera, int orden, String monto) {
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.movimiento_billetera
                    (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto, saldo_disponible_posterior,
                     saldo_retenido_posterior, glosa, registrado_en)
                VALUES (gen_random_uuid(), ?, ?, ?, 'DEBITO', ?::numeric, 0, 0, 'Prueba del libro', now())
                """,
                original,
                billetera,
                orden,
                monto);
    }

    private BigDecimal entro(UUID billetera) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT coalesce(sum(m.monto), 0) FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.transaccion_billetera t ON t.id = m.transaccion_id
                         WHERE m.cuenta_billetera_id = ? AND t.clave_idempotencia LIKE 'restitucion-entrega:%'""",
                        billetera)
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName(
            "Dado un movimiento que salió de dos billeteras · Cuando se recupera una parte · Entonces cada una recibe en proporción a lo que puso y la suma es exacta")
    void entreVarios() {
        UUID uno = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("100.00"));
        UUID otro = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("100.00"));
        leSaco(uno, 2, "50.00");
        leSaco(otro, 3, "50.00");

        String acto = pedido(cobro("PAGO", "30.01", "deposito G-" + UUID.randomUUID()));
        avisoVencido();

        var salida = autorizarActo(autoriza, acto);

        assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
        assertThat(entro(uno).add(entro(otro))).isEqualByComparingTo("30.01");
        assertThat(entro(uno).subtract(entro(otro)).abs()).isEqualByComparingTo("0.01");
    }

    @Test
    @DisplayName(
            "Dada la billetera de quien esperaba inactiva · Cuando se autoriza lo recuperado y después se reactiva · Entonces se registra igual, queda listado y se entrega una sola vez")
    void inactivaQuedaPendiente() {
        UUID esperaba = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("100.00"));
        leSaco(esperaba, 2, "100.00");
        dslFixtura.execute("UPDATE nucleo_financiero.cuenta_billetera SET estado = 'CONGELADA' WHERE id = ?", esperaba);
        String acto = pedidoYaAvisado();

        var salida = autorizarActo(autoriza, acto);

        assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
        assertThat(entregas()).isZero();
        var traza = new Traza(UUID.randomUUID().toString());
        assertThat(pendientes.pendientes(null, 500, traza)).contains(UUID.fromString(acto));

        assertThat(pendientes.pendientes(UUID.fromString(acto), 500, traza)).doesNotContain(UUID.fromString(acto));

        dslFixtura.execute("UPDATE nucleo_financiero.cuenta_billetera SET estado = 'ACTIVA' WHERE id = ?", esperaba);
        pendientes.entregar(UUID.fromString(acto), traza);
        pendientes.entregar(UUID.fromString(acto), traza);

        assertThat(entregas()).isEqualTo(1);
        assertThat(entro(esperaba)).isEqualByComparingTo("30.00");
        assertThat(pendientes.pendientes(null, 500, traza)).doesNotContain(UUID.fromString(acto));
    }

    @Test
    @DisplayName(
            "Dado la entrega encendida y una cuenta contable sin definir · Cuando arranca el servicio · Entonces no arranca")
    void sinCuentasNoArranca() {
        assertThatThrownBy(() -> new EntregaDeLoRecuperado(
                        true,
                        true,
                        UUID.randomUUID(),
                        (logica, moneda) -> Optional.empty(),
                        null,
                        null,
                        null,
                        null,
                        null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RESTITUCION_COBRADA");
        assertThatThrownBy(() -> new EntregaDeLoRecuperado(
                        true,
                        false,
                        UUID.randomUUID(),
                        (logica, moneda) -> Optional.empty(),
                        null,
                        null,
                        null,
                        null,
                        null))
                .hasMessageContaining("aviso previo");
    }
}
