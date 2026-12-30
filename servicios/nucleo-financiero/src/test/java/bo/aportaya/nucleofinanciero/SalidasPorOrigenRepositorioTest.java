package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.AplicarSalidasDePersona;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAportes;
import bo.aportaya.nucleofinanciero.dominio.OrigenDeSalidas;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Que frena cada origen de las salidas: la cuota con saldo solo la frena cumplimiento. Con el rol del servicio. */
class SalidasPorOrigenRepositorioTest extends BaseDeSalidasFrenadas {

    private void decide(OrigenDeSalidas origen, boolean habilitadas, OffsetDateTime cuando) {
        var caso = casoDeUso();
        transaccion.execute(t -> caso.aplicar(new AplicarSalidasDePersona.SalidasActualizadas(
                UUID.randomUUID(), UUID.randomUUID(), origen, a.usuario(), habilitadas, cuando)));
    }

    private ConsumoDeAportes.Resultado pagaLaCuota() {
        var cuota = cobrado(a, "100.00", "BOB", "BILLETERA_MOVIL");
        return comoServicio(() -> procesar(cuota)).resultado();
    }

    private void noSacaDineroPorOtroLado() {
        UUID otra = otraBilletera();
        assertThat(rechazo(() -> pedirRetiro("100.00")).codigo().valor()).isEqualTo("AP-CU11-22");
        assertThat(rechazo(() -> transferir(a.usuario(), a.billetera(), otra, "100.00"))
                        .codigo()
                        .valor())
                .isEqualTo("AP-CU12-03");
        for (String motivo : List.of("INVERSION_VOLUNTARIA", "COMPRA_EN_MERCADO")) {
            assertThat(rechazo(() -> apartar(motivo)).codigo().valor())
                    .as(motivo)
                    .isEqualTo("AP-CU13-20");
        }
    }

    private int avisosDePlazo() {
        return contar(
                """
                SELECT count(*)::int FROM nucleo_financiero.evento_dominio
                 WHERE tipo = 'nucleo_financiero.plazo_de_persona' AND agregado_id = ?
                """,
                a.usuario());
    }

    @Test
    @DisplayName(
            "identidad: paga su cuota y la aparta; no retira, no transfiere, no compra, y no se avisa ningun plazo")
    void identidad() {
        decide(OrigenDeSalidas.IDENTIDAD, false, AYER);
        noSacaDineroPorOtroLado();
        assertThat(apartar("APORTE_PROGRAMADO")).isNotNull();
        assertThat(pagaLaCuota()).isEqualTo(ConsumoDeAportes.Resultado.APLICADO);
        assertThat(saldo()).isEqualTo("900.00");
        assertThat(avisosDePlazo()).isZero();
    }

    @Test
    @DisplayName("cumplimiento: nada sale, tampoco la cuota")
    void cumplimiento() {
        decide(OrigenDeSalidas.CUMPLIMIENTO, false, AYER);
        noSacaDineroPorOtroLado();
        assertThat(rechazo(() -> apartar("APORTE_PROGRAMADO")).codigo().valor()).isEqualTo("AP-CU13-20");
        assertThat(pagaLaCuota()).isEqualTo(ConsumoDeAportes.Resultado.NO_APLICADO);
        assertThat(saldo()).isEqualTo("1000.00");
        assertThat(avisosDePlazo()).isEqualTo(1);
    }

    @Test
    @DisplayName("los dos: nada sale; y con el mismo rechazo que con uno solo")
    void losDos() {
        decide(OrigenDeSalidas.IDENTIDAD, false, AYER);
        var porUno = rechazo(() -> pedirRetiro("100.00"));
        decide(OrigenDeSalidas.CUMPLIMIENTO, false, AYER);
        var porLosDos = rechazo(() -> pedirRetiro("100.00"));
        assertThat(porLosDos.codigo()).isEqualTo(porUno.codigo());
        assertThat(porLosDos.getMessage()).isEqualTo(porUno.getMessage());
        noSacaDineroPorOtroLado();
        assertThat(pagaLaCuota()).isEqualTo(ConsumoDeAportes.Resultado.NO_APLICADO);
        assertThat(saldo()).isEqualTo("1000.00");
    }

    @Test
    @DisplayName("en desorden: un aviso viejo no pisa al nuevo, y cada origen se ordena aparte")
    void enDesorden() {
        decide(OrigenDeSalidas.CUMPLIMIENTO, true, AYER.plusHours(2));
        decide(OrigenDeSalidas.CUMPLIMIENTO, false, AYER);
        decide(OrigenDeSalidas.IDENTIDAD, false, AYER.minusHours(5));
        noSacaDineroPorOtroLado();
        assertThat(pagaLaCuota()).isEqualTo(ConsumoDeAportes.Resultado.APLICADO);
        assertThat(avisosDePlazo()).as("solo el primero, que no detiene nada").isEqualTo(1);
    }
}
