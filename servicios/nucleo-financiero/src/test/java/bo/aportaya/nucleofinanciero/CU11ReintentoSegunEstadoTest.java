package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-11 · quien perdio la respuesta repite su clave, y para entonces la orden pudo avanzar. Por HTTP y con el rol real. */
class CU11ReintentoSegunEstadoTest extends BaseConRolReal {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"PENDIENTE", "AUTORIZADA", "EN_PROCESO", "PAGADA", "RECHAZADA", "REVERSADA"})
    @DisplayName("reintento · la misma clave devuelve la misma orden, en el estado en que esté")
    void mismaOrden(String estado) {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        var primera = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));
        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(201);
        String orden = primera.json().path("ordenRetiroId").asText();
        String saldos = saldos(billetera);
        dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = ? WHERE id = ?::uuid", estado, orden);

        var otra = retirar(destino, "100.00", clave, null);

        assertThat(otra.estado()).as(otra.crudo()).isEqualTo(201);
        assertThat(otra.json().path("ordenRetiroId").asText()).isEqualTo(orden);
        assertThat(otra.json().path("estado").asText()).isEqualTo(estado);
        assertThat(saldos(billetera)).as("repetir no mueve ni retiene").isEqualTo(saldos);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        billetera))
                .isEqualTo(1);
    }
}
