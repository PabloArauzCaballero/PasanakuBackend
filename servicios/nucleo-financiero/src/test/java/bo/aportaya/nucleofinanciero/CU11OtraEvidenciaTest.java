package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-11 · quien no recibio la respuesta repite con la misma clave y otro codigo: recibe el retiro que ya pidio. */
class CU11OtraEvidenciaTest extends BaseConRolReal {

    private int gastadas() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?", persona);
    }

    @Test
    @DisplayName(
            "reintento · hecho o rechazado, la misma clave con otra evidencia devuelve el mismo retiro y no gasta la nueva")
    void elMismo() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        var primero = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));
        assertThat(primero.estado()).as(primero.crudo()).isEqualTo(201);
        String orden = primero.json().path("ordenRetiroId").asText();
        assertThat(gastadas()).isOne();

        for (String estado : new String[] {"AUTORIZADA", "PAGADA", "RECHAZADA"}) {
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.orden_retiro SET estado = ? WHERE id = ?",
                    estado,
                    UUID.fromString(orden));
            var otra = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));
            assertThat(otra.estado()).as(estado + otra.crudo()).isBetween(200, 201);
            assertThat(otra.json().path("ordenRetiroId").asText()).as(estado).isEqualTo(orden);
            assertThat(otra.json().path("estado").asText()).isEqualTo(estado);
        }
        assertThat(gastadas()).isOne();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?",
                        billetera))
                .isOne();
    }
}
