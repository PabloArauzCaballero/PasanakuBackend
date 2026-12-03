package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-20 · ataques de la revisora independiente a EJEC-20 (aportes.periodo_recaudado). Solo lectura del codigo
 * revisado; datos sinteticos contra PostgreSQL real.
 */
class CU21Rev20AtaquesTest extends BaseDePeriodoRecaudado {

    private int pagos(UUID obligacion) {
        return contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", obligacion);
    }

    @Test
    @DisplayName("R20 atomicidad: si la transaccion del ultimo pago se revierte, no queda aviso ni pago")
    void rollbackNoDejaAviso() {
        var p = periodoCon(2);
        pagar(p.obligaciones().get(0), p.ctx(), "500.00");
        UUID ultima = p.obligaciones().get(1);

        assertThatThrownBy(() -> transaccion.execute(t -> {
                    cobroCU.acreditar(
                            new EntradaCobro(
                                    "rev20-" + UUID.randomUUID(),
                                    ultima,
                                    bob("500.00"),
                                    bob("0.00"),
                                    "BILLETERA_MOVIL",
                                    "ref-rev20",
                                    Optional.empty(),
                                    false,
                                    true),
                            p.ctx());
                    // Con el pago y el aviso ya escritos en la transaccion, algo posterior falla.
                    throw new IllegalStateException("falla posterior al pago");
                }))
                .isInstanceOf(IllegalStateException.class);

        assertThat(avisos(p.periodoId())).isZero();
        assertThat(pagos(ultima)).isZero();
        assertThat(faltante(p.periodoId())).isEqualByComparingTo("500.00");
        // Y el pago verdadero, despues, si avisa.
        pagar(ultima, p.ctx(), "500.00");
        assertThat(avisos(p.periodoId())).isEqualTo(1);
    }

    @Test
    @DisplayName("R20 rafaga: 6 cuotas acreditadas todas a la vez dejan exactamente UN aviso (8 periodos)")
    void rafagaDeSeis() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            for (int ronda = 0; ronda < 8; ronda++) {
                var p = periodoCon(6);
                var barrera = new CyclicBarrier(6);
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
                assertThat(faltante(p.periodoId())).as("ronda %d", ronda).isEqualByComparingTo(BigDecimal.ZERO);
                assertThat(avisos(p.periodoId())).as("ronda %d", ronda).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("R20 webhook doble concurrente: 8 envios con la MISMA clave del ultimo pago dejan 1 pago y 1 aviso")
    void webhookDobleConcurrente() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            for (int ronda = 0; ronda < 5; ronda++) {
                var p = periodoCon(2);
                pagar(p.obligaciones().get(0), p.ctx(), "500.00");
                UUID ultima = p.obligaciones().get(1);
                String clave = "rev20-doble-" + UUID.randomUUID();
                var barrera = new CyclicBarrier(8);
                List<Future<?>> envios = new ArrayList<>();
                for (int i = 0; i < 8; i++) {
                    envios.add(pool.submit(() -> {
                        barrera.await();
                        return pagarCon(ultima, p.ctx(), "500.00", clave);
                    }));
                }
                int fallas = 0;
                for (Future<?> envio : envios) {
                    try {
                        envio.get();
                    } catch (java.util.concurrent.ExecutionException e) {
                        fallas++;
                    }
                }
                assertThat(fallas).as("ronda %d: reintentos con error", ronda).isZero();
                assertThat(pagos(ultima)).as("ronda %d", ronda).isEqualTo(1);
                assertThat(avisos(p.periodoId())).as("ronda %d", ronda).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName(
            "R20 reversa concurrente: reversa de una cuota a la vez que se paga la ultima; el re-pago que completa avisa siempre")
    void reversaConcurrenteConElUltimoPago() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 8; ronda++) {
                var p = periodoCon(3);
                pagar(p.obligaciones().get(0), p.ctx(), "500.00");
                pagar(p.obligaciones().get(1), p.ctx(), "500.00");
                var barrera = new CyclicBarrier(2);
                Future<?> reversa = pool.submit(() -> {
                    barrera.await();
                    return revertir(reverso(p.obligaciones().get(0), "500.00"));
                });
                Future<?> ultimo = pool.submit(() -> {
                    barrera.await();
                    return pagar(p.obligaciones().get(2), p.ctx(), "500.00");
                });
                reversa.get();
                ultimo.get();
                int antes = avisos(p.periodoId());
                assertThat(faltante(p.periodoId())).as("ronda %d", ronda).isEqualByComparingTo("500.00");
                assertThat(antes).as("ronda %d: 0 o 1 segun el orden", ronda).isBetween(0, 1);

                pagar(p.obligaciones().get(0), p.ctx(), "500.00");
                assertThat(faltante(p.periodoId())).isEqualByComparingTo(BigDecimal.ZERO);
                assertThat(avisos(p.periodoId()))
                        .as("ronda %d: la transicion final a completo siempre avisa", ronda)
                        .isEqualTo(antes + 1);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
