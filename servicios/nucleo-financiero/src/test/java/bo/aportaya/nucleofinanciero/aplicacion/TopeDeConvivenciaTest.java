package bo.aportaya.nucleofinanciero.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-16 (REV-10, 2.ª pasada) · el corte de la convivencia del step-up es CONFIGURACION validada al arrancar: falta o
 * invalida, el servicio no arranca. La fecha la decide Pablo (P-18); el runbook es docs/operacion/step-up-corte.md.
 * (Reemplaza al tope duro de R10-04, que fijaba la fecha en el codigo.)
 */
class TopeDeConvivenciaTest {

    private static StepUpDeAprobacion con(String fecha) {
        return new StepUpDeAprobacion(
                (a, e, t) -> Optional.empty(),
                new bo.aportaya.nucleofinanciero.infraestructura.EvidenciaMfaConsumidaRepositorio(),
                fecha);
    }

    @Test
    @DisplayName(
            "correcto: una fecha ISO-8601 con zona se toma tal cual, tambien la que decida Pablo despues del 15-12")
    void fechaValida() {
        assertThat(con("2026-12-15T00:00:00Z").exigidoDesde()).isEqualTo(OffsetDateTime.parse("2026-12-15T00:00:00Z"));
        assertThat(con("2027-01-31T04:00:00-04:00").exigidoDesde())
                .isEqualTo(OffsetDateTime.parse("2027-01-31T04:00:00-04:00"));
    }

    @Test
    @DisplayName("invalido: vacia, sin zona o ilegible, no arranca (regla 90.3.4: nada de un valor inventado)")
    void fechaInvalida() {
        assertThatThrownBy(() -> con(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> con("  ")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> con("2026-12-15")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> con("2026-12-15T00:00:00")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> con("el quince")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("rechaza · R10-20: sin la variable de entorno el application.yml real no trae un corte por omision:"
            + " la propiedad no se resuelve y el servicio no arranca (regla 90.3.4)")
    void sinVariableNoHayCortePorOmision() throws java.io.IOException {
        var entorno = new org.springframework.core.env.StandardEnvironment();
        // Solo el archivo de configuracion: ni variables de entorno ni propiedades del sistema de la maquina.
        entorno.getPropertySources()
                .remove(org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        entorno.getPropertySources()
                .remove(org.springframework.core.env.StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        for (var fuente : new org.springframework.boot.env.YamlPropertySourceLoader()
                .load("application", new org.springframework.core.io.ClassPathResource("application.yml"))) {
            entorno.getPropertySources().addLast(fuente);
        }

        assertThatThrownBy(() -> entorno.getProperty("aportaya.step-up.operadores.exigido-desde"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("STEP_UP_EXIGIDO_DESDE");
    }
}
