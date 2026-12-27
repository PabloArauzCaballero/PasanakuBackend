package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * R-DES-10 · un pago de otro importe frena por su lado: ninguna devolucion, por muchas que lleguen, lo compensa. Lo cierra una persona.
 * Y una devolucion solo cuenta para su orden, por su importe y una vez. PostgreSQL y rol reales.
 */
class CU28PagoDeOtroImporteTest extends EscenarioDeDevolucion {

    static Stream<Arguments> casos() {
        return IntStream.range(0, 12).mapToObj(i -> Arguments.of(i / 4, i / 2 % 2 == 1, i % 2 == 1));
    }

    @ParameterizedTest(name = "{0} devoluciones, confirmada antes por su importe: {1}, devoluciones primero: {2}")
    @MethodSource("casos")
    @DisplayName(
            "Dado un pago de otro importe · Cuando llegan 0, 1 o 2 devoluciones, repetidas y en cualquier orden · Entonces"
                    + " la entrega no se paga otra vez y su incidencia sigue abierta hasta que la cierra una persona")
    void loFrenaSiempre(int devoluciones, boolean confirmadaAntes, boolean devolucionesPrimero) {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        String n = orden.toString().substring(0, 8);
        if (confirmadaAntes) {
            pago(orden, "PAGO-" + n);
        }
        for (int vez = 0; vez < 2; vez++) {
            if (devolucionesPrimero) {
                devolver(orden, n, devoluciones);
                pago(orden, "OTRO-" + n, "5999.99");
            } else {
                pago(orden, "OTRO-" + n, "5999.99");
                devolver(orden, n, devoluciones);
            }
        }

        assertThat(sinDevolver(orden)).as("la discrepancia no se compensa").isPositive();
        assertThat(discrepancias(c, "ABIERTA")).isEqualTo(1);
        assertThatThrownBy(() -> emitida(c)).isInstanceOf(RuntimeException.class);
        if (!devolucionesPrimero || devoluciones == 0) {
            assertThat(estadoDeLaOrden(orden)).isEqualTo(confirmadaAntes ? "ACREDITADA" : "RETENIDA");
            assertThat(eventos("entregas.desembolso_devuelto")).isZero();
            assertThatThrownBy(() -> liberarEnLaBase(orden, "SUELTA-" + n)).hasMessageContaining("R-DES-10");
        }
    }

    @Test
    @DisplayName(
            "Dada una devolución repetida o de otro importe · Cuando hay dos pagos · Entonces cuenta una sola vez, o ninguna, y no se libera")
    void repetidaODeOtroImporte() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        String n = orden.toString().substring(0, 8);
        pago(orden, "PAGO-" + n + "-1");
        pago(orden, "PAGO-" + n + "-2");
        for (int vez = 0; vez < 3; vez++) {
            devolucion(orden, "DEV-" + n, "ERROR_DEL_BANCO", "6000.00");
            devolucion(orden, "PARCIAL-" + n, "ERROR_DEL_BANCO", "5999.99");
        }
        // La que ya vino por otro importe no pasa a contar por decir ahora el de la orden: se contradice.
        devolucion(orden, "PARCIAL-" + n, "ERROR_DEL_BANCO", "6000.00");

        assertThat(sinDevolver(orden)).isEqualTo(1);
        assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
    }

    @Test
    @DisplayName(
            "Dada una devolución ya usada por una orden · Cuando el banco la informa para otra · Entonces no cuenta: la otra no se libera y queda para conciliar")
    void laDeOtraOrdenNoCuenta() {
        Caso una = caso(true, true);
        UUID ordenUna = emitida(una);
        pago(ordenUna, "PAGO-" + ordenUna);
        String referencia = "DEV-" + ordenUna.toString().substring(0, 8);
        devolucion(ordenUna, referencia, "ERROR_DEL_BANCO", "6000.00");
        assertThat(estadoDeLaOrden(ordenUna)).isEqualTo("DEVUELTA_POR_BANCO");

        Caso otra = caso(true, true);
        UUID ordenOtra = emitida(otra);
        pago(ordenOtra, "PAGO-" + ordenOtra);
        devolucion(ordenOtra, referencia, "ERROR_DEL_BANCO", "6000.00");
        devolucion(ordenOtra, referencia, "ERROR_DEL_BANCO", "6000.00");

        assertThat(estadoDeLaOrden(ordenOtra)).isEqualTo("ACREDITADA");
        assertThat(sinDevolver(ordenOtra)).isEqualTo(1);
        assertThat(incidencias(otra)).isEqualTo(1);
        assertThatThrownBy(() -> liberarEnLaBase(ordenOtra, referencia)).hasMessageContaining("R-DES-10");
        assertThat(sinDevolver(ordenUna)).as("la primera no cambia").isZero();
    }

    @Test
    @DisplayName(
            "Dada una devolución por otro importe · Cuando llega un pago por otro importe con la misma referencia y después una devolución entera · Entonces el pago queda anotado y la entrega no se paga otra vez")
    void laMismaReferenciaParaDosHechos() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        String n = orden.toString().substring(0, 8);
        devolucion(orden, "OTRO-" + n, "ERROR_DEL_BANCO", "3000.00");
        pago(orden, "OTRO-" + n, "5000.00");
        pago(orden, "OTRO-" + n, "5000.00");
        devolucion(orden, "DEV-" + n, "ERROR_DEL_BANCO", "6000.00");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");
        assertThat(discrepancias(c, "ABIERTA"))
                .as("la devolucion y el pago, una de cada uno")
                .isEqualTo(2);
        assertThat(sinDevolver(orden)).isPositive();
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
        assertThatThrownBy(() -> emitida(c)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> liberarEnLaBase(orden, "SUELTA-" + n)).hasMessageContaining("R-DES-10");
    }

    @Test
    @DisplayName(
            "Dado un pago ya anotado por su importe · Cuando llega con la misma referencia y otro importe · Entonces es otro hecho: queda para conciliar y ninguna devolución lo compensa")
    void elMismoPagoPorOtroImporte() {
        for (boolean repetidoAntes : new boolean[] {false, true}) {
            Caso c = caso(true, true);
            UUID orden = emitida(c);
            String n = orden.toString().substring(0, 8);
            pago(orden, "PAGO-" + n);
            if (repetidoAntes) {
                pago(orden, "OTRO-" + n);
                devolucion(orden, "DEV-" + n + "-1", "ERROR_DEL_BANCO", "6000.00");
            }
            String referencia = repetidoAntes ? "OTRO-" + n : "PAGO-" + n;
            pago(orden, referencia, "5000.00");
            pago(orden, referencia, "5000.00");
            devolucion(orden, "DEV-" + n + "-2", "ERROR_DEL_BANCO", "6000.00");

            assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");
            assertThat(sinDevolver(orden)).isEqualTo(1);
            assertThatThrownBy(() -> emitida(c)).isInstanceOf(RuntimeException.class);
        }
    }

    private void devolver(UUID orden, String n, int cuantas) {
        IntStream.rangeClosed(1, cuantas)
                .forEach(i -> devolucion(orden, "DEV-" + n + "-" + i, "ERROR_DEL_BANCO", "6000.00"));
    }

    private int discrepancias(Caso c, String estado) {
        return contar(
                """
                SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND estado = ?
                   AND evidencias -> 0 ->> 'referenciaProveedor' LIKE 'OTRO-%'""",
                c.entregaId(), estado);
    }
}
