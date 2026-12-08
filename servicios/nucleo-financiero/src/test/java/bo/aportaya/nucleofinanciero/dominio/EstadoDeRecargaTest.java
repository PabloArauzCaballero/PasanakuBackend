package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EstadoDeRecargaTest {

    @Test
    @DisplayName("EXPIRADA no pasa a ACREDITADA: un pago tardio es discrepancia, no acreditacion")
    void expiradaNoSeAcredita() {
        assertThat(EstadoDeRecarga.EXPIRADA.puedePasarA(EstadoDeRecarga.ACREDITADA))
                .isFalse();
        assertThat(EstadoDeRecarga.RECHAZADA.puedePasarA(EstadoDeRecarga.ACREDITADA))
                .isFalse();
    }

    @Test
    void pendientePuedeTerminarDeTresFormasYAcreditadaSoloReversarse() {
        for (var destino :
                new EstadoDeRecarga[] {EstadoDeRecarga.ACREDITADA, EstadoDeRecarga.RECHAZADA, EstadoDeRecarga.EXPIRADA
                }) {
            assertThat(EstadoDeRecarga.PENDIENTE.puedePasarA(destino)).isTrue();
        }
        assertThat(EstadoDeRecarga.PENDIENTE.puedePasarA(EstadoDeRecarga.REVERSADA))
                .isFalse();
        assertThat(EstadoDeRecarga.ACREDITADA.puedePasarA(EstadoDeRecarga.REVERSADA))
                .isTrue();
        assertThat(EstadoDeRecarga.ACREDITADA.puedePasarA(EstadoDeRecarga.PENDIENTE))
                .isFalse();
    }

    @Test
    void ningunEstadoPasaASiMismoYSoloPendienteNoEsFinal() {
        for (var e : EstadoDeRecarga.values()) {
            assertThat(e.puedePasarA(e)).isFalse();
            assertThat(e.esFinal()).isEqualTo(e != EstadoDeRecarga.PENDIENTE);
        }
    }

    @Test
    void unValorDeLaBaseDesconocidoOVacioSeRechaza() {
        assertThat(EstadoDeRecarga.de("ACREDITADA")).isEqualTo(EstadoDeRecarga.ACREDITADA);
        assertThatThrownBy(() -> EstadoDeRecarga.de("INVENTADO")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EstadoDeRecarga.de(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
