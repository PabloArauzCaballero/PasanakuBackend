package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.infraestructura.AliasDeCorreoDeOperador;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** D-7: en produccion cada cargo lo tiene una persona con su casilla; los alias son solo de TEST. */
class CU08AliasDeCorreoTest {

    private static AliasDeCorreoDeOperador con(String... perfiles) {
        var entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        return new AliasDeCorreoDeOperador(entorno);
    }

    @Test
    @DisplayName("Dado el entorno de prueba · Cuando se da de alta un operador con alias · Entonces se admite")
    void enPruebaValenAlias() {
        assertThatCode(() -> con("test").exigirCasillaPropia("casilla+seguridad1@aportaya.test"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Dado produccion · Cuando se da de alta un operador con alias · Entonces AP-CU08-24")
    void enProduccionNo() {
        for (var perfiles : new String[][] {{"prod"}, {"production", "test"}, {}}) {
            assertThatThrownBy(() -> con(perfiles).exigirCasillaPropia("casilla+seguridad1@aportaya.test"))
                    .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> org.assertj.core.api.Assertions.assertThat(
                                    e.codigo().valor())
                            .isEqualTo("AP-CU08-24"));
        }
        assertThatCode(() -> con("prod").exigirCasillaPropia("persona@aportaya.test"))
                .doesNotThrowAnyException();
    }
}
