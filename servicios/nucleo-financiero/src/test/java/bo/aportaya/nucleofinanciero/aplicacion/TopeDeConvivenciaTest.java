package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R10-04 (REV-10) · el fin de la convivencia del step-up del aprobador tiene un tope duro en el codigo. */
class TopeDeConvivenciaTest {

    private static StepUpDeAprobacion con(String fecha) {
        return new StepUpDeAprobacion((a, e, t) -> Optional.empty(), new EvidenciaMfaConsumidaRepositorio(), fecha);
    }

    @Test
    @DisplayName("limite: el tope exacto (2026-12-15T00:00:00Z) o una fecha anterior arrancan")
    void hastaElTope() {
        assertThat(con("2026-12-15T00:00:00Z").exigidoDesde()).isEqualTo(StepUpDeAprobacion.TOPE_DE_CONVIVENCIA);
    }

    @Test
    @DisplayName("invalido: un segundo despues del tope, o 9999-12-31, no arranca")
    void despuesDelTope() {
        assertThatThrownBy(() -> con("2026-12-15T00:00:01Z"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tope");
        assertThatThrownBy(() -> con("9999-12-31T00:00:00Z")).isInstanceOf(IllegalStateException.class);
    }
}
