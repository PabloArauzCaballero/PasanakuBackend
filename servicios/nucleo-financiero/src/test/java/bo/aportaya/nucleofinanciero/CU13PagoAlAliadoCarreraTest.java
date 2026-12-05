package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado.SalidaPago;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-13 / CU-139 · el pago contra el reloj (CORR-C H5.S1.M3, nucleo): la marca {@code ejecucion_pendiente} impide el
 * vencimiento, la liberacion publica {@code retencion_liberada} con la compra, y la carrera la gana uno solo.
 */
class CU13PagoAlAliadoCarreraTest extends BaseDePagoAlAliado {

    @Test
    @DisplayName(
            "concurrencia con el reloj: la retención vencida SIN marca se libera y publica retencion_liberada; CON marca no vence y se paga")
    void vencimientoRespetaLaMarca() {
        UUID compraVencida = UUID.randomUUID();
        UUID vencida = retenerCompraAAliado("50.00", compraVencida, Optional.empty());
        UUID marcada = retencion;
        transaccion.execute(t -> {
            pagoCU.marcarEjecucionPendiente(marcada, publicidad);
            pagoCU.marcarEjecucionPendiente(marcada, publicidad); // idempotente
            return null;
        });

        // El reloj salta 8 dias: las dos ya pasaron su vencimiento de 7.
        Reloj adelantado = () -> Instant.now().plus(java.time.Duration.ofDays(8));
        CU13RetenerSaldo vencimiento = retencionConReloj(adelantado);
        int liberadas = transaccion.execute(t -> vencimiento.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(),
                new bo.aportaya.plataforma.dominio.Traza(UUID.randomUUID().toString()))));

        assertThat(liberadas).isGreaterThanOrEqualTo(1);
        assertThat(estadoDe(vencida)).isEqualTo("LIBERADA");
        assertThat(estadoDe(marcada)).as("con ejecucion_pendiente no vence").isEqualTo("VIGENTE");
        var evento = dsl.fetchOne(
                "SELECT payload::text FROM nucleo_financiero.evento_dominio WHERE tipo='nucleo_financiero.retencion_liberada' AND agregado_id=?",
                vencida);
        assertThat(evento).isNotNull();
        assertThat(evento.get(0, String.class))
                .contains("\"referenciaId\": \"" + compraVencida + "\"")
                .contains("COMPRA_A_ALIADO");
        System.out.println("EVENTO | retencion_liberada por vencimiento -> " + evento.get(0, String.class));

        SalidaPago pago = pagar("pago-v", marcada, publicidad);
        assertThat(sistemaFx.sumas(pago.transaccionId())[0]).isEqualByComparingTo("120.00");
    }

    @Test
    @DisplayName(
            "concurrencia: confirmar (marca + pago) contra el vencimiento en dos hilos — gana uno solo, nunca liberada y pagada")
    void carreraPagoContraVencimiento() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            UUID r = retenerCompraAAliado("10.00", UUID.randomUUID(), Optional.empty());
            Reloj adelantado = () -> Instant.now().plus(java.time.Duration.ofDays(8));
            CU13RetenerSaldo vencimiento = retencionConReloj(adelantado);
            var listo = new CountDownLatch(1);
            var hilos = Executors.newFixedThreadPool(2);
            List<Callable<String>> tareas = new ArrayList<>();
            tareas.add(() -> {
                listo.await();
                try {
                    transaccion.execute(t -> {
                        pagoCU.marcarEjecucionPendiente(r, publicidad);
                        return null;
                    });
                    pagar("carrera-" + r, r, publicidad);
                    return "PAGADA";
                } catch (ErrorDeNegocio e) {
                    return codigo(e);
                }
            });
            tareas.add(() -> {
                listo.await();
                transaccion.execute(t -> vencimiento.vencerCaducadas(ContextoSesion.deSistema(
                        UUID.randomUUID(),
                        new bo.aportaya.plataforma.dominio.Traza(
                                UUID.randomUUID().toString()))));
                return "VENCIO";
            });
            var futuros = tareas.stream().map(hilos::submit).toList();
            listo.countDown();
            String pago = futuros.get(0).get();
            futuros.get(1).get();
            hilos.shutdown();

            String estado = estadoDe(r);
            int asientos = asientosDe(r);
            if ("PAGADA".equals(pago)) {
                assertThat(estado).isEqualTo("EJECUTADA");
                assertThat(asientos).isEqualTo(1);
            } else {
                assertThat(pago).isEqualTo("AP-CU13-03");
                assertThat(estado).isEqualTo("LIBERADA");
                assertThat(asientos).isZero();
            }
            System.out.println(
                    "CARRERA | vuelta " + vuelta + " pago=" + pago + " retencion=" + estado + " asientos=" + asientos);
        }
    }

    @Test
    @DisplayName(
            "rechaza que el titular libere por /cierre una retención con la entrega ya confirmada (revisión F1 y F1-bis): AP-CU13-05 y el pago al aliado sigue asentando")
    void titularNoLiberaUnaRetencionMarcada() {
        transaccion.execute(t -> {
            pagoCU.marcarEjecucionPendiente(retencion, publicidad);
            return null;
        });

        assertThatThrownBy(() -> transaccion.execute(t -> retencionCU.liberar(retencion, contextoDe(usuario))))
                .isInstanceOf(ErrorDeNegocio.class)
                // F1-bis: el titular no cierra una retencion de compra con NINGUN desenlace, marcada o no (AP-CU13-05).
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"))
                .hasMessageContaining("compra");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");

        SalidaPago pago = pagar("pago-f1", retencion, publicidad);
        assertThat(estadoDe(retencion)).isEqualTo("EJECUTADA");
        assertThat(sistemaFx.sumas(pago.transaccionId())[0]).isEqualByComparingTo("120.00");
        System.out.println("F1 | titular libera retencion marcada -> AP-CU13-05, retencion VIGENTE; pago -> "
                + pago.transaccionId() + " EJECUTADA");
    }

    /**
     * Revision F1-bis: antes el titular cancelaba por {@code /cierre}; ahora la cancelacion la pide {@code publicidad}
     * por {@code liberarRetencionDeCompra} (el titular recibe AP-CU13-05, ver {@code CU13CierreDeCompraAAliadoTest}).
     * El requisito de esta prueba no cambia: sin la marca se puede cancelar, y el pago posterior responde AP-CU13-03.
     */
    @Test
    @DisplayName(
            "concurrencia: sin la marca, la compra se puede cancelar (publicidad libera antes de la entrega) y el pago posterior responde AP-CU13-03")
    void titularLiberaSinMarca() {
        assertThatThrownBy(() -> transaccion.execute(t -> retencionCU.liberar(retencion, contextoDe(usuario))))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"));
        transaccion.execute(t -> pagoCU.liberar(retencion, publicidad));
        assertThat(estadoDe(retencion)).isEqualTo("LIBERADA");
        assertThatThrownBy(() -> pagar("pago-f1b", retencion, publicidad))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-03"));
    }
}
