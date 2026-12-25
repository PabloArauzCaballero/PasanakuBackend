package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-12 · el rescate de una persona nunca sale del capital de otra (P0 de T2, R-BIL-39), por HTTP y con el rol real de la base:
 * dos personas invierten 1000 y la primera pide 1005,63.
 */
class CU12RescateDeOtroTest extends BaseDeRescatesReales {

    @Test
    @DisplayName(
            "Dadas dos personas con 1000 invertidos cada una · Cuando se rescatan 1005,63 de la primera · Entonces se rechaza con AP-CU12-18 · Y cada una cobra sus 1000")
    void nadieCobraDelCapitalDeOtro() throws Exception {
        assertThat(rescatar(billetera, "1005.63", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");

        assertThat(rescatar(billetera, "1000.00", ordenDePersona).estado()).isEqualTo(200);
        assertThat(rescatar(suBilletera, "1000.00", ordenDeOtra).estado()).isEqualTo(200);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(saldos(suBilletera)).isEqualTo("1000.00/0.00");
        assertThat(rescatar(billetera, "0.01", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
    }

    @Test
    @DisplayName(
            "rechaza · sin decir de qué inversión sale, con una que no existe o hacia la billetera de otra persona: AP-CU12-17")
    void inversionQueNoEsSuya() throws Exception {
        assertThat(rescatar(billetera, "10.00", null).codigo()).isEqualTo("AP-CU12-17");
        assertThat(rescatar(billetera, "10.00", UUID.randomUUID()).codigo()).isEqualTo("AP-CU12-17");
        assertThat(rescatar(billetera, "10.00", ordenDeOtra).codigo()).isEqualTo("AP-CU12-17");
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");
    }
}
