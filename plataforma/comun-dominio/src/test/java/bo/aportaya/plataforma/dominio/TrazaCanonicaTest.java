package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** R5-12 / R12-03 / R12-13 · la unica regla de identificador de traza (HTTP, Kafka, outbox, log). Puro. */
class TrazaCanonicaTest {

    @ParameterizedTest(name = "«{0}» -> {1}")
    @CsvSource({
        "85cba161-e67e-4462-86dd-b7546dae3215, 85cba161-e67e-4462-86dd-b7546dae3215",
        "85CBA161-E67E-4462-86DD-B7546DAE3215, 85cba161-e67e-4462-86dd-b7546dae3215",
        "85cba161e67e446286ddb7546dae3215, 85cba161-e67e-4462-86dd-b7546dae3215"
    })
    @DisplayName("UUID canonico (en cualquier caso) o 32 hex de NGINX: se acepta, en minusculas")
    void acepta(String entrada, String esperado) {
        assertThat(Traza.canonico(entrada)).contains(esperado);
    }

    @ParameterizedTest(name = "«{0}»")
    @NullSource
    @ValueSource(
            strings = {
                "",
                "abc",
                "1-1-1-1-1",
                "85cba161-e67e-4462-86dd-b7546dae3215\nFALSA",
                "85cba161-e67e-4462-86dd-b7546dae321Z",
                "\"},\"nivel\":\"ERROR"
            })
    @DisplayName("todo lo demas se rechaza: quien lo recibe no lo propaga")
    void rechaza(String entrada) {
        assertThat(Traza.canonico(entrada)).isEmpty();
    }
}
