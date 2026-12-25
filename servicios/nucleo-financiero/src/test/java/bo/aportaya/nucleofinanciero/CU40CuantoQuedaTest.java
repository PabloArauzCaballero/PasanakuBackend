package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-40 · el rechazo por limite le dice a quien pide cuanto puede todavia, por HTTP y con el rol real de la base. */
class CU40CuantoQuedaTest extends BaseConRolReal {

    private Http pedir(UUID destino, String monto) {
        UUID clave = UUID.randomUUID();
        return retirar(destino, monto, clave, evidencia(destino, monto, clave));
    }

    @Test
    @DisplayName("rechaza · dice cuanto queda como dato, en cadena y con su moneda; pedir justo eso entra, y despues queda 0.00")
    void queda() {
        fixtura.limite("RETIRO", "ESTANDAR", "DIA", new BigDecimal("500.00"), null);
        UUID destino = cuentaDeCobroLista();

        var pasado = pedir(destino, "500.01");
        assertThat(pasado.estado()).as(pasado.crudo()).isEqualTo(422);
        assertThat(pasado.codigo()).isEqualTo("AP-CU40-02");
        assertThat(pasado.json().at("/detalle/disponible").isTextual()).isTrue();
        assertThat(pasado.json().at("/detalle/disponible").asText()).isEqualTo("500.00");
        assertThat(pasado.json().at("/detalle/moneda").asText()).isEqualTo("BOB");

        var justo = pedir(destino, "500.00");
        assertThat(justo.estado()).as(justo.crudo()).isEqualTo(201);
        assertThat(pedir(destino, "20.00").json().at("/detalle/disponible").asText())
                .isEqualTo("0.00");
    }
}
