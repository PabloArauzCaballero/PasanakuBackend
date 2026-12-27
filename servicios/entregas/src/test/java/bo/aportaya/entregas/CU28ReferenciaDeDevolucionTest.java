package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-28 · la referencia con que el banco devuelve se mira antes de marcar: si otra orden ya la uso o no entra en la columna, no se
 * mueve plata y queda un caso para una persona. PostgreSQL y rol reales.
 */
class CU28ReferenciaDeDevolucionTest extends EscenarioDeDevolucion {

    /** Sin ningun pago hecho ni posible: la cuenta de R-DES-10 da cero y se llegaria a marcar. */
    private UUID retenidaSinPagos(Caso c) {
        UUID orden = emitida(c);
        dslFixtura.execute(
                "UPDATE entregas.intento_desembolso SET resultado = 'FALLIDO', codigo_error = 'CUENTA_INACTIVA', finalizado_en = now() WHERE orden_desembolso_id = ?",
                orden);
        dslFixtura.execute("UPDATE entregas.orden_desembolso SET estado = 'RETENIDA' WHERE id = ?", orden);
        return orden;
    }

    @Test
    @DisplayName(
            "Dada una referencia de devolución que otra orden ya usó · Cuando el banco la informa para una orden sin pagos · Entonces queda un solo caso para conciliar y ninguna de las dos cambia")
    void yaUsadaEnOtraOrden() {
        Caso una = caso(true, true);
        UUID ordenUna = emitida(una);
        String referencia = "DEV-" + ordenUna.toString().substring(0, 8);
        devolucion(ordenUna, referencia, "ERROR_DEL_BANCO", "6000.00");
        Caso otra = caso(true, true);
        UUID ordenOtra = retenidaSinPagos(otra);

        for (int vez = 0; vez < 2; vez++) {
            assertThat(devolucion(ordenOtra, referencia, "ERROR_DEL_BANCO", "6000.00")
                            .estadoDeLaOrden())
                    .isEqualTo("RETENIDA");
        }

        assertThat(incidencias(otra)).isEqualTo(1);
        assertThat(estadoDeLaOrden(ordenUna)).isEqualTo("DEVUELTA_POR_BANCO");
    }

    @Test
    @DisplayName(
            "Dada una referencia de más de 80 caracteres · Cuando el banco devuelve un pago · Entonces no se mueve nada, no cuenta como devolución y queda un caso por referencia")
    void demasiadoLarga() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-R2");
        String larga = "D".repeat(90);

        for (String referencia : List.of(larga, larga, larga + "2")) {
            assertThat(devolucion(orden, referencia, "ERROR_DEL_BANCO", "6000.00")
                            .estadoDeLaOrden())
                    .isEqualTo("ACREDITADA");
        }

        assertThat(incidencias(c)).isEqualTo(2);
        assertThat(sinDevolver(orden)).isEqualTo(1);
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");

        devolucion(orden, "D".repeat(80), "ERROR_DEL_BANCO", "6000.00");
        assertThat(estadoDeLaOrden(orden)).as("80 entra").isEqualTo("DEVUELTA_POR_BANCO");
    }

    @Test
    @DisplayName(
            "concurrencia: la misma referencia para dos órdenes a la vez: una se aplica y la otra queda para conciliar, sin errores")
    void dosOrdenesALaVez() {
        for (int i = 0; i < 8; i++) {
            Caso una = caso(true, true);
            Caso otra = caso(true, true);
            UUID ordenUna = emitida(una);
            UUID ordenOtra = emitida(otra);
            String referencia = "DEV-" + ordenUna.toString().substring(0, 8);

            var primera = CompletableFuture.supplyAsync(
                    () -> devolucion(ordenUna, referencia, "ERROR_DEL_BANCO", "6000.00"));
            var segunda = CompletableFuture.supplyAsync(
                    () -> devolucion(ordenOtra, referencia, "ERROR_DEL_BANCO", "6000.00"));
            primera.join();
            segunda.join();

            assertThat(List.of(estadoDeLaOrden(ordenUna), estadoDeLaOrden(ordenOtra)))
                    .containsExactlyInAnyOrder("DEVUELTA_POR_BANCO", "RETENIDA");
            assertThat(incidencias(una) + incidencias(otra)).isEqualTo(1);
        }
    }
}
