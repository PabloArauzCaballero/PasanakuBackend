package bo.aportaya.entregas.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.infraestructura.EvidenciaStepUpRepositorio;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R10-04 (REV-10) · el fin de la convivencia sin step-up tiene un tope duro en el codigo: no se puede correr. */
class TopeDeConvivenciaTest {

    private static ExigenciaDeStepUp con(String fecha) {
        return new ExigenciaDeStepUp((a, e, t) -> Optional.empty(), new EvidenciaStepUpRepositorio(), fecha);
    }

    @Test
    @DisplayName("limite: el tope exacto (2026-12-15T00:00:00Z) o una fecha anterior arrancan")
    void hastaElTope() {
        assertThat(con("2026-12-15T00:00:00Z").exigidoDesde()).isEqualTo(ExigenciaDeStepUp.TOPE_DE_CONVIVENCIA);
        assertThat(con("2026-12-01T00:00:00Z").exigidoDesde()).isBefore(ExigenciaDeStepUp.TOPE_DE_CONVIVENCIA);
    }

    @Test
    @DisplayName("invalido: un segundo despues del tope, o 9999-12-31, no arranca (no se prolonga en silencio)")
    void despuesDelTope() {
        assertThatThrownBy(() -> con("2026-12-15T00:00:01Z"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("tope");
        assertThatThrownBy(() -> con("9999-12-31T00:00:00Z")).isInstanceOf(IllegalStateException.class);
    }
}
