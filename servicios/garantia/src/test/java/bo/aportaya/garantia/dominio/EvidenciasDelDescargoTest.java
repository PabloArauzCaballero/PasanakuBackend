package bo.aportaya.garantia.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EvidenciasDelDescargoTest {

    @Test
    @DisplayName("correcto y limite · un arreglo se acepta tal cual, vacio tambien")
    void legibles() {
        for (String bien : new String[] {"[]", "[{\"tipo\":\"NUMERO_DE_COMPROBANTE\",\"valor\":\"123\"}]"}) {
            assertThat(EvidenciasDelDescargo.legibles(bien)).isEqualTo(bien);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "no es json",
                "{}",
                "",
                "null",
                "[1,",
                "[] sobra",
                "[\"\\u0000\"]",
                "[{\"\\u0000\":1}]",
                "[1e999999]",
                "[\"\\ud800\"]",
                "[{\"\\ud83d\":1}]"
            })
    @DisplayName("invalido · otra cosa es AP-CU25-13, no un error de la base")
    void ilegibles(String mal) {
        assertThatThrownBy(() -> EvidenciasDelDescargo.legibles(mal))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU25-13"));
    }
}
