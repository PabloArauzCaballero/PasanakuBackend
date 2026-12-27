package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetencionesVencidas.Corrida;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 250 · la retencion de una compra espera un rato mas que las otras, por si el aviso de la entrega viene atrasado. */
class CU13MargenDeLaCompraTest extends BaseDeRetencionesVencidas {

    @Test
    @DisplayName(
            "compensa · la entrega que se confirmo a tiempo y llega tarde por una caida se cobra: la de una compra espera el margen, las demas no")
    void elMargenDeLaCompra() {
        Duration unDia = Duration.ofHours(24);
        UUID enTurno = otra(cuenta, "COMPRA_EN_MERCADO", "OFERTA_MERCADO", true);
        Reloj unDiaDeCaida = () -> Instant.now().plus(Duration.ofDays(7)).plus(Duration.ofHours(23));
        var trabajo = trabajo(unDiaDeCaida, unDia);

        assertThat(trabajo.correr(sistema()))
                .as("solo la que no es de una compra")
                .isEqualTo(new Corrida(1, 0));
        assertThat(estadoDe(enTurno)).isEqualTo("LIBERADA");
        assertThat(trabajo.atrasadas(sistema()).sinLiberar())
                .as("esperar el margen no es estar atrasada")
                .isZero();
        transaccion.executeWithoutResult(t -> pagoCU.marcarEjecucionPendiente(retencion, publicidad));
        pagar("a-tiempo", retencion, publicidad);
        assertThat(asientosDe(retencion)).isOne();

        UUID nadieLaEntrego = compraDe("3.00");
        Reloj pasadoElMargen = () -> Instant.now().plus(Duration.ofDays(8)).plus(Duration.ofMinutes(1));
        assertThat(trabajo(pasadoElMargen, unDia).correr(sistema())).isEqualTo(new Corrida(1, 0));
        assertThat(estadoDe(nadieLaEntrego)).isEqualTo("LIBERADA");
    }

    @Test
    @DisplayName("rechaza un margen menor que lo que publicidad tarda en reintentar: el servicio no arranca")
    void margenCorto() {
        assertThatThrownBy(() -> trabajo(EN_OCHO_DIAS, Duration.ofMinutes(59)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("margen");
    }
}
