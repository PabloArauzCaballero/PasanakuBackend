package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU14RevertirAporte;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * EJEC-20 · {@code aportes} avisa {@code aportes.periodo_recaudado} por el outbox, en la transaccion del pago que completa
 * el periodo, una vez por transicion de incompleto a completo. Contra PostgreSQL real; el relevo a Kafka no se ejercita
 * aca (es el de siempre, {@code OutboxE2ETest} de comun-mensajeria).
 */
class CU21PeriodoRecaudadoTest extends BaseDePeriodoRecaudado {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @DisplayName(
            "Dado un período con tres cuotas periódicas de Bs 500 y dos ya pagadas · Cuando se acredita la última · Entonces queda un único aviso periodo_recaudado COMPLETO del período, sin importes")
    void periodoCompletoPublicaUno() throws Exception {
        var p = periodoCon(3);
        for (UUID o : p.obligaciones()) {
            pagar(o, p.ctx(), "500.00");
        }

        assertThat(avisos(p.periodoId())).isEqualTo(1);
        JsonNode cuerpo = JSON.readTree(payloadDelAviso(p.periodoId()));
        assertThat(cuerpo.get("periodoId").asText()).isEqualTo(p.periodoId().toString());
        assertThat(cuerpo.get("grupoId").asText()).isEqualTo(p.grupoId().toString());
        assertThat(cuerpo.get("motivo").asText()).isEqualTo("COMPLETO");
        assertThat(cuerpo.has("monto")).isFalse();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM aportes.evento_dominio
                         WHERE tipo = ? AND agregado = 'periodo' AND estado = 'PENDIENTE'
                        """,
                        TIPO))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un período con una cuota pendiente · Cuando se acreditan las demás y la última se paga a medias · Entonces no queda ningún aviso periodo_recaudado")
    void periodoIncompletoNoPublica() {
        var p = periodoCon(3);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");
        pagar(p.obligaciones().get(1), p.ctx(), "500.00");
        assertThat(avisos(p.periodoId())).isZero();

        pagar(p.obligaciones().get(2), p.ctx(), "250.00");
        assertThat(avisos(p.periodoId())).isZero();

        pagar(p.obligaciones().get(2), p.ctx(), "250.00");
        assertThat(avisos(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado el pago que completó el período · Cuando el mismo pago llega otra vez con la misma clave · Entonces sigue habiendo un solo aviso periodo_recaudado")
    void ultimoPagoDuplicadoSigueUno() {
        var p = periodoCon(2);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");
        var original = pagarCon(p.obligaciones().get(1), p.ctx(), "500.00", "cob-ultimo");
        var repetido = pagarCon(p.obligaciones().get(1), p.ctx(), "500.00", "cob-ultimo");

        assertThat(repetido.pagoId()).isEqualTo(original.pagoId());
        assertThat(repetido.esNuevo()).isFalse();
        assertThat(avisos(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: las dos ultimas cuotas acreditadas a la vez dejan exactamente UN aviso (10 periodos)")
    void dosAcreditacionesConcurrentesUno() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 10; ronda++) {
                var p = periodoCon(2);
                var barrera = new CyclicBarrier(2);
                List<Future<?>> envios = new ArrayList<>();
                for (UUID o : p.obligaciones()) {
                    envios.add(pool.submit(() -> {
                        barrera.await();
                        return pagar(o, p.ctx(), "500.00");
                    }));
                }
                for (Future<?> envio : envios) {
                    envio.get();
                }
                assertThat(avisos(p.periodoId())).as("ronda %d", ronda).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName(
            "Dado un período recaudado y avisado · Cuando una reversa devuelve una cuota a PENDIENTE · Entonces el aviso no se retracta y el recaudo vuelve a informar faltante · Y el nuevo pago de esa cuota avisa otra vez")
    void reversaNoRetractaYElRePagoAvisaDeNuevo() {
        var p = periodoCon(2);
        for (UUID o : p.obligaciones()) {
            pagar(o, p.ctx(), "500.00");
        }
        assertThat(avisos(p.periodoId())).isEqualTo(1);

        var salida = revertir(reverso(p.obligaciones().get(1), "500.00"));

        assertThat(salida.resultado()).isEqualTo(CU14RevertirAporte.Resultado.REVERTIDO);
        assertThat(avisos(p.periodoId())).as("sin retractacion ni aviso nuevo").isEqualTo(1);
        // Lo que entregas vuelve a preguntar antes de fondear (regla 98.4.2): el dueño ya dice que falta.
        assertThat(faltante(p.periodoId())).isEqualByComparingTo("500.00");

        pagar(p.obligaciones().get(1), p.ctx(), "500.00");
        assertThat(avisos(p.periodoId()))
                .as("nueva transicion incompleto->completo")
                .isEqualTo(2);
    }

    @Test
    @DisplayName(
            "Dado un período ya recaudado · Cuando se paga un recargo de mora del período · Entonces no queda otro aviso periodo_recaudado")
    void recargoNoAvisa() {
        var p = periodoCon(1);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");
        UUID recargo = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO aportes.obligacion_aporte
                    (id, grupo_id, periodo_id, cupo_id, participante_id, tipo, monto_esperado,
                     moneda, monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia,
                     estado, fecha_vencimiento, fecha_fin_gracia, dias_mora, version, obligacion_origen_id)
                SELECT ?, grupo_id, periodo_id, cupo_id, participante_id, 'RECARGO_MORA', 20.00,
                       'BOB', 0, 0, 0, 0, 'PENDIENTE', current_date + 1, current_date + 1, 0, 0, id
                  FROM aportes.obligacion_aporte WHERE id = ?
                """,
                recargo,
                p.obligaciones().get(0));

        pagar(recargo, p.ctx(), "20.00");

        assertThat(avisos(p.periodoId())).isEqualTo(1);
    }
}
