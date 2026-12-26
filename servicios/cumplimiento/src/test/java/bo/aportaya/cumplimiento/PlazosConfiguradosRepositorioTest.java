package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.dominio.PlazoDeCumplimiento.Tipo;
import bo.aportaya.cumplimiento.infraestructura.PlazosConfigurados;
import bo.aportaya.cumplimiento.infraestructura.PlazosRepositorio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Locale;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

/** R-UIF-24 · cuanto puede esperar una alerta sin analista lo define Cumplimiento: nunca lo pone el codigo. */
class PlazosConfiguradosRepositorioTest extends BaseDeCumplimiento {

    private static PlazosConfigurados con(String perfil, String horas) {
        var entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfil);
        for (Tipo tipo : Tipo.values()) {
            entorno.setProperty(
                    "cumplimiento.plazos.dias-de-aviso."
                            + tipo.name().toLowerCase(Locale.ROOT).replace('_', '-'),
                    "3");
        }
        return new PlazosConfigurados(dsl, new PlazosRepositorio(), Reloj.delSistema(), entorno, horas);
    }

    @ParameterizedTest
    @ValueSource(strings = {"production", "staging"})
    @DisplayName("sin ese numero no arranca en produccion, y dice que falta y quien lo define")
    void enProduccion(String perfil) {
        assertThatThrownBy(() -> con(perfil, ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CUMPLIMIENTO_HORAS_PARA_TOMAR_UNA_ALERTA")
                .hasMessageContaining("Cumplimiento");
        assertThatCode(() -> con(perfil, "12")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-3", "doce", "1.5"})
    @DisplayName("invalido: un valor que no es un entero positivo no arranca en ningun entorno")
    void invalido(String horas) {
        assertThatThrownBy(() -> con("local", horas)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName(
            "en desarrollo y TEST arranca y queda sin definir; al definirlo se guarda, y volver a arrancar no cambia desde cuando rige")
    void sinDefinir() {
        dslFixtura.execute("DELETE FROM cumplimiento.plazo_de_cumplimiento");
        con("local", "").run(null);
        assertThat(contar("SELECT count(*)::int FROM cumplimiento.plazo_de_cumplimiento"))
                .isEqualTo(Tipo.values().length);
        assertThat(
                        contar(
                                "SELECT count(*)::int FROM cumplimiento.plazo_de_cumplimiento WHERE horas_para_tomarla IS NOT NULL"))
                .isZero();
        dslFixtura.execute("UPDATE cumplimiento.plazo_de_cumplimiento SET rige_desde = '2020-01-01'");
        con("local", "12").run(null);
        assertThat(
                        contar(
                                """
                        SELECT count(*)::int FROM cumplimiento.plazo_de_cumplimiento
                         WHERE rige_desde = '2020-01-01' AND (horas_para_tomarla = 12) IS NOT DISTINCT FROM
                               (CASE WHEN tipo = 'ALERTA_SIN_ANALISTA' THEN true END)
                        """))
                .isEqualTo(Tipo.values().length);
        dslFixtura.execute("DELETE FROM cumplimiento.plazo_de_cumplimiento");
    }
}
