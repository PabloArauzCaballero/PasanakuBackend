package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.infraestructura.ConfiguracionDeCriterios;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** La configuracion reservada: completa, ausente o mal escrita. Valores SINTETICOS. */
class CriteriosDeCotejoTest {

    @Test
    @DisplayName("aceptado: las cinco variables bien escritas")
    void completa() {
        assertThat(CriteriosDeCotejo.leer(" 0.5 ", "nombre+fecha; DOCUMENTO ", "NOMBRE", "S.R.L.; De Prueba", "1"))
                .get()
                .satisfies(c -> {
                    assertThat(c.reglasFuerte()).hasSize(2);
                    assertThat(c.palabrasSinPeso()).containsExactly("srl", "de prueba");
                    assertThat(c.toString()).doesNotContain("NOMBRE");
                });
    }

    @Test
    @DisplayName("limite: sin ninguna variable no hay configuracion, y exigirla falla cerrado")
    void ausente() {
        assertThat(CriteriosDeCotejo.leer("", " ", null, "", "")).isEmpty();
        assertThatThrownBy(CriteriosSinteticos.SIN_CONFIGURAR::exigir)
                .isInstanceOf(FuenteDeListas.ListasNoDisponibles.class);
    }

    @ParameterizedTest(name = "{5}")
    @DisplayName("invalido: incompleta o mal escrita se rechaza nombrando la variable y nunca su valor")
    @CsvSource({
        "'',   NOMBRE,       NOMBRE, x,  1,  CRIBADO_CRITERIOS_UMBRAL_SIMILITUD",
        "0,    NOMBRE,       NOMBRE, x,  1,  CRIBADO_CRITERIOS_UMBRAL_SIMILITUD",
        "1.01, NOMBRE,       NOMBRE, x,  1,  CRIBADO_CRITERIOS_UMBRAL_SIMILITUD",
        "NaN,  NOMBRE,       NOMBRE, x,  1,  CRIBADO_CRITERIOS_UMBRAL_SIMILITUD",
        "0.5,  secreto,      NOMBRE, x,  1,  CRIBADO_CRITERIOS_REGLAS_FUERTE",
        "0.5,  NOMBRE+,      NOMBRE, x,  1,  CRIBADO_CRITERIOS_REGLAS_FUERTE",
        "0.5,  NOMBRE,       ';',    x,  1,  CRIBADO_CRITERIOS_REGLAS_REVISAR",
        "0.5,  NOMBRE,       NOMBRE, '', 1,  CRIBADO_CRITERIOS_PALABRAS_SIN_PESO",
        "0.5,  NOMBRE,       NOMBRE, x,  0,  CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS",
        "0.5,  NOMBRE,       NOMBRE, x,  un, CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS"
    })
    void invalida(String umbral, String fuerte, String revisar, String palabras, String dias, String variable) {
        assertThatThrownBy(() -> CriteriosDeCotejo.leer(umbral, fuerte, revisar, palabras, dias))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith(variable)
                .hasMessageNotContaining("secreto");
    }

    @Test
    @DisplayName("invalido: con una sola variable cargada el servicio no arranca")
    void noArranca() {
        new ApplicationContextRunner()
                .withUserConfiguration(ConfiguracionDeCriterios.class)
                .withPropertyValues("cumplimiento.cribado.criterios.umbral-similitud=0.5")
                .run(contexto -> assertThat(contexto).hasFailed());
        new ApplicationContextRunner()
                .withUserConfiguration(ConfiguracionDeCriterios.class)
                .run(contexto -> assertThat(contexto).hasNotFailed());
    }
}
