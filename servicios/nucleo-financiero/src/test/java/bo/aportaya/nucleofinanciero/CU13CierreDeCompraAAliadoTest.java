package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-13 / CU-139 · quien cierra una retencion {@code COMPRA_A_ALIADO} (revision F1-bis, CORR-C H5.S1.M6–M8): solo su
 * flujo dueno — {@code publicidad} por {@code liberarRetencionDeCompra} o {@code pagarAlAliado}, o el vencimiento.
 * Contra Postgres real. Las salidas «F1BIS |» son la evidencia.
 */
class CU13CierreDeCompraAAliadoTest extends BaseDePagoAlAliado {

    @Test
    @DisplayName(
            "concurrencia: publicidad libera (cancela) una retención de compra sin la entrega confirmada: LIBERADA, la plata vuelve y se publica retencion_liberada")
    void publicidadLiberaSinMarca() {
        String[] antes = saldos();
        var salida = transaccion.execute(t -> pagoCU.liberar(retencion, publicidad));

        assertThat(salida.estado()).isEqualTo("LIBERADA");
        assertThat(estadoDe(retencion)).isEqualTo("LIBERADA");
        assertThat(saldos()[1]).isEqualTo("0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE tipo='nucleo_financiero.retencion_liberada' AND agregado_id=?",
                        retencion))
                .isEqualTo(1);
        assertThatThrownBy(() -> pagar("pago-cancelada", retencion, publicidad))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-03"));
        assertThat(asientosDe(retencion)).isZero();
        System.out.println("F1BIS | publicidad libera sin marca -> LIBERADA | disponible/retenido " + antes[0] + "/"
                + antes[1] + " -> " + String.join("/", saldos()) + " | pago despues -> AP-CU13-03");
    }

    @Test
    @DisplayName(
            "rechaza que publicidad libere una retención con la entrega confirmada: AP-CU13-03 y el pago al aliado sigue asentando")
    void publicidadNoLiberaUnaMarcada() {
        transaccion.execute(t -> {
            pagoCU.marcarEjecucionPendiente(retencion, publicidad);
            return null;
        });
        assertThatThrownBy(() -> transaccion.execute(t -> pagoCU.liberar(retencion, publicidad)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-03"));
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
        var pago = pagar("pago-marcada", retencion, publicidad);
        assertThat(sistemaFx.sumas(pago.transaccionId())[0]).isEqualByComparingTo("120.00");
        System.out.println(
                "F1BIS | publicidad libera marcada -> AP-CU13-03; pago -> EJECUTADA asientos=" + asientosDe(retencion));
    }

    @Test
    @DisplayName(
            "rechaza la liberación de compra para otro motivo (AP-CU13-05) y si la pide un usuario final u otro servicio (AP-CU13-09)")
    void soloComprasYSoloPublicidad() {
        UUID disputa = transaccion
                .execute(t -> retencionCU.retener(
                        EntradaRetencion.simple(cuenta, Dinero.de("10.00", Moneda.BOB), "DISPUTA"),
                        "ret-disputa-" + UUID.randomUUID(),
                        contextoDe(usuario)))
                .retencionId();
        assertThatThrownBy(() -> transaccion.execute(t -> pagoCU.liberar(disputa, publicidad)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"));
        assertThat(estadoDe(disputa)).isEqualTo("VIGENTE");

        for (var quien : new bo.aportaya.plataforma.dominio.ContextoSesion[] {
            contextoDe(usuario), comoServicio("SERVICIO_ENTREGAS")
        }) {
            assertThatThrownBy(() -> transaccion.execute(t -> pagoCU.liberar(retencion, quien)))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-09"));
        }
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
    }

    @Test
    @DisplayName(
            "rechaza que el titular cierre por /cierre una retención COMPRA_A_ALIADO, LIBERADA o EJECUTADA, antes y después de la confirmación (F1-bis): AP-CU13-05, saldos intactos y el aliado cobra")
    void titularNoCierraUnaCompraConNingunDesenlace() {
        for (boolean marcada : new boolean[] {false, true}) {
            if (marcada) {
                transaccion.execute(t -> {
                    pagoCU.marcarEjecucionPendiente(retencion, publicidad);
                    return null;
                });
            }
            for (String desenlace : new String[] {"LIBERADA", "EJECUTADA"}) {
                assertThatThrownBy(() -> transaccion.execute(t -> "LIBERADA".equals(desenlace)
                                ? retencionCU.liberar(retencion, contextoDe(usuario))
                                : retencionCU.ejecutar(retencion, contextoDe(usuario))))
                        .isInstanceOf(ErrorDeNegocio.class)
                        .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-05"))
                        .hasMessageContaining("compra");
                assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
                assertThat(saldos()).containsExactly("380.00", "120.00");
                System.out.println("F1BIS | titular /cierre " + desenlace + (marcada ? " con" : " sin")
                        + " marca -> AP-CU13-05 | retencion VIGENTE | disponible/retenido "
                        + String.join("/", saldos()));
            }
        }
        var pago = pagar("pago-f1bis", retencion, publicidad);
        assertThat(estadoDe(retencion)).isEqualTo("EJECUTADA");
        assertThat(asientosDe(retencion)).isEqualTo(1);
        assertThat(sistemaFx.sumas(pago.transaccionId())[0]).isEqualByComparingTo("120.00");
        assertThat(saldos()).containsExactly("380.00", "0.00");
        System.out.println("F1BIS | pago al aliado despues -> " + pago.transaccionId() + " EJECUTADA asientos="
                + asientosDe(retencion) + " | disponible/retenido " + String.join("/", saldos()));
    }

    @Test
    @DisplayName(
            "rechaza que el titular cierre por /cierre una retención de otro motivo que no sea su inversión, LIBERADA o EJECUTADA: AP-CU13-05 y sigue VIGENTE")
    void otrosMotivosNoLosCierraElTitular() {
        for (String motivo : List.of("DISPUTA", "APORTE_PROGRAMADO", "ANTIFRAUDE", "COMISION_PENDIENTE")) {
            UUID ajena = retenerPorElTitular(motivo, "10.00");
            for (boolean libera : new boolean[] {true, false}) {
                assertThatThrownBy(() -> transaccion.execute(t -> libera
                                ? retencionCU.liberar(ajena, contextoDe(usuario))
                                : retencionCU.ejecutar(ajena, contextoDe(usuario))))
                        .as(motivo)
                        .isInstanceOf(ErrorDeNegocio.class)
                        .extracting(x -> ((ErrorDeNegocio) x).codigo().valor())
                        .isEqualTo("AP-CU13-05");
            }
            assertThat(estadoDe(ajena)).as(motivo).isEqualTo("VIGENTE");
        }
        assertThat(estadoDe(retencion)).as("la de la compra no se toca").isEqualTo("VIGENTE");
    }

    UUID retenerPorElTitular(String motivo, String monto) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        EntradaRetencion.simple(cuenta, Dinero.de(monto, Moneda.BOB), motivo),
                        "ret-" + motivo + "-" + UUID.randomUUID(),
                        contextoDe(usuario)))
                .retencionId();
    }

    /** {disponible, retenido} de la billetera del comprador, como cadena con 2 decimales. */
    String[] saldos() {
        var f = dsl.fetchOne(
                "SELECT saldo_disponible::text, saldo_retenido::text FROM nucleo_financiero.cuenta_billetera WHERE id=?",
                cuenta);
        return new String[] {f.get(0, String.class), f.get(1, String.class)};
    }
}
