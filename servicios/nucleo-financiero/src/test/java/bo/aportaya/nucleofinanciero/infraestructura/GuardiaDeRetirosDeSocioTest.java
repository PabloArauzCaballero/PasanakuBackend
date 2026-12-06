package bo.aportaya.nucleofinanciero.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Los retiros del socio no se encienden en produccion sin el dictamen L-11 (D4, ADR-065 §2; H3 de R0 #620). */
class GuardiaDeRetirosDeSocioTest {

    private static final String RETIROS = "aportaya.socios.retiros.habilitados";
    private static final String DICTAMEN = "aportaya.socios.retiros.dictamen-l11";

    private ApplicationContextRunner en(String perfil) {
        return new ApplicationContextRunner()
                .withUserConfiguration(GuardiaDeRetirosDeSocio.class)
                .withInitializer(c -> c.getEnvironment().setActiveProfiles(perfil));
    }

    private static String causaRaiz(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return String.valueOf(t.getMessage());
    }

    @Test
    @DisplayName("invalido: rechaza arrancar en produccion con los retiros encendidos y sin dictamen L-11")
    void rechazaProduccionEncendidaSinDictamen() {
        en("production").withPropertyValues(RETIROS + "=true").run(c -> {
            assertThat(c).hasFailed();
            assertThat(causaRaiz(c.getStartupFailure())).contains("SOCIOS_RETIROS_DICTAMEN_L11");
        });
    }

    @Test
    @DisplayName("invalido: rechaza arrancar en produccion con los retiros encendidos y el dictamen en false explicito")
    void rechazaProduccionEncendidaConDictamenFalso() {
        en("production")
                .withPropertyValues(RETIROS + "=true", DICTAMEN + "=false")
                .run(c -> assertThat(c).hasFailed());
    }

    @Test
    @DisplayName("correcto: arranca en produccion con los retiros apagados")
    void arrancaProduccionApagada() {
        en("production").withPropertyValues(RETIROS + "=false").run(c -> assertThat(c)
                .hasNotFailed());
    }

    @Test
    @DisplayName("limite: arranca en produccion sin la propiedad (por omision los retiros estan apagados)")
    void arrancaProduccionSinLaPropiedad() {
        en("production").run(c -> assertThat(c).hasNotFailed());
    }

    @Test
    @DisplayName("correcto: arranca en TEST (perfil local) con los retiros encendidos y sin dictamen")
    void arrancaEnTestEncendida() {
        en("local").withPropertyValues(RETIROS + "=true").run(c -> assertThat(c).hasNotFailed());
    }

    @Test
    @DisplayName("limite: arranca en produccion con los retiros encendidos cuando alguien declaro el dictamen L-11")
    void arrancaProduccionConDictamen() {
        en("production")
                .withPropertyValues(RETIROS + "=true", DICTAMEN + "=true")
                .run(c -> assertThat(c).hasNotFailed());
    }

    @ParameterizedTest(name = "invalido: produccion rechaza la bandera escrita como ''{0}''")
    @ValueSource(strings = {"true", "TRUE", "1", "on", "yes"})
    @DisplayName("invalido: cualquier valor que Spring lee como true enciende la guardia")
    void rechazaTodasLasFormasDeTrue(String valor) {
        en("production").withPropertyValues(RETIROS + "=" + valor).run(c -> assertThat(c)
                .hasFailed());
    }

    @ParameterizedTest(name = "limite: produccion arranca con la bandera ''{0}''")
    @ValueSource(strings = {"false", "0", "off", "no"})
    @DisplayName("limite: las formas de false no la encienden")
    void arrancaConTodasLasFormasDeFalse(String valor) {
        en("production").withPropertyValues(RETIROS + "=" + valor).run(c -> assertThat(c)
                .hasNotFailed());
    }

    @ParameterizedTest(name = "invalido: staging rechaza la bandera ''{0}'' sin dictamen")
    @ValueSource(strings = {"true", "1", "on", "yes"})
    @DisplayName("invalido: staging (entorno productivo) tambien rechaza arrancar sin dictamen")
    void rechazaStaging(String valor) {
        en("staging").withPropertyValues(RETIROS + "=" + valor).run(c -> assertThat(c)
                .hasFailed());
    }

    @Test
    @DisplayName("limite: staging arranca con la bandera en 1 si el dictamen L-11 esta declarado")
    void arrancaStagingConDictamen() {
        en("staging").withPropertyValues(RETIROS + "=1", DICTAMEN + "=true").run(c -> assertThat(c)
                .hasNotFailed());
    }
}
