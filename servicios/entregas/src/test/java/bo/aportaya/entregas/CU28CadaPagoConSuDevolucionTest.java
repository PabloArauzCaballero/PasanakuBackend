package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * R-DES-10 · se libera solo cuando cada pago hecho o posible tiene su devolucion. La tabla completa: 0, 1 y 2 pagos informados, 0, 1
 * y 2 devoluciones, con y sin un intento del que no se sabe si pago, y llegando primero unos o las otras. PostgreSQL y rol reales.
 */
class CU28CadaPagoConSuDevolucionTest extends EscenarioDeDevolucion {

    static Stream<Arguments> casos() {
        return IntStream.range(0, 36).mapToObj(i -> Arguments.of(i / 12, i / 4 % 3, i / 2 % 2 == 1, i % 2 == 1));
    }

    @ParameterizedTest(name = "{0} pagos, {1} devoluciones, intento sin desenlace: {2}, devoluciones primero: {3}")
    @MethodSource("casos")
    @DisplayName(
            "Dados unos pagos y unas devoluciones · Cuando llegan en cualquier orden · Entonces la entrega se libera"
                    + " solo si cada pago hecho o posible tiene su devolución")
    void tabla(int pagos, int devoluciones, boolean sinDesenlace, boolean devolucionesPrimero) {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        String n = orden.toString().substring(0, 8);
        int hechosOPosibles = pagos + (sinDesenlace ? 1 : 0);
        intentosAbiertos(orden, hechosOPosibles);

        if (devolucionesPrimero) {
            devolver(orden, n, devoluciones);
            pagar(orden, n, pagos);
        } else {
            pagar(orden, n, pagos);
            devolver(orden, n, devoluciones);
        }
        // Los avisos se repiten: no cambian nada.
        pagar(orden, n, pagos);
        devolver(orden, n, devoluciones);

        boolean liberada = devoluciones > 0 && devoluciones >= hechosOPosibles;
        assertThat("DEVUELTA_POR_BANCO".equals(estadoDeLaOrden(orden))).isEqualTo(liberada);
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(liberada ? 1 : 0);
        assertThat(eventos("entregas.entrega_reversada"))
                .as("se deshace lo asentado, y solo al liberar")
                .isEqualTo(liberada ? eventos("entregas.desembolso_acreditado") : 0);
        if (liberada) {
            assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
            boolean volvioDeMas = devoluciones > hechosOPosibles;
            assertThat(incidencias(c))
                    .as("solo por la plata que volvio de mas")
                    .isEqualTo(volvioDeMas && devoluciones == 2 ? 1 : 0);
            if (!volvioDeMas) {
                assertThat(emitida(c)).isNotNull();
            }
            return;
        }
        assertThatThrownBy(() -> emitida(c)).isInstanceOf(RuntimeException.class);
        assertThat(sinDevolver(orden)).isEqualTo(hechosOPosibles - devoluciones);
        if (devoluciones > 0) {
            assertThat(estadoDeLaOrden(orden)).isEqualTo(devolucionesPrimero || pagos == 0 ? "RETENIDA" : "ACREDITADA");
            assertThat(incidencias(c)).isGreaterThanOrEqualTo(devoluciones);
            assertThatThrownBy(() -> liberarEnLaBase(orden, "DEV-" + n + "-1")).hasMessageContaining("R-DES-10");
        }
    }

    private void pagar(UUID orden, String n, int cuantos) {
        IntStream.rangeClosed(1, cuantos).forEach(i -> pago(orden, "PAGO-" + n + "-" + i));
    }

    private void devolver(UUID orden, String n, int cuantas) {
        IntStream.rangeClosed(1, cuantas)
                .forEach(i -> devolucion(orden, "DEV-" + n + "-" + i, "ERROR_DEL_BANCO", "6000.00"));
    }

    /** Un intento por cada pago hecho o posible, todos sin respuesta todavia. Sin ninguno, el que hubo fallo. */
    private void intentosAbiertos(UUID orden, int cuantos) {
        dslFixtura.execute(
                "UPDATE entregas.intento_desembolso SET resultado = ?, codigo_error = 'TIMEOUT', finalizado_en = now() WHERE orden_desembolso_id = ?",
                cuantos == 0 ? "FALLIDO" : "TIMEOUT",
                orden);
        for (int i = 2; i <= cuantos; i++) {
            dslFixtura.execute(
                    """
                    INSERT INTO entregas.intento_desembolso
                        (id, orden_desembolso_id, numero_intento, iniciado_en, finalizado_en, resultado, codigo_error)
                    VALUES (gen_random_uuid(), ?, ?, now(), now(), 'TIMEOUT', 'TIMEOUT')""",
                    orden,
                    i);
        }
    }

    private int sinDevolver(UUID orden) {
        return contar("SELECT entregas.fn_des_pagos_sin_devolver(?, NULL)", orden);
    }

    private void liberarEnLaBase(UUID orden, String referencia) {
        dslFixtura.execute(
                """
                UPDATE entregas.orden_desembolso SET estado = 'DEVUELTA_POR_BANCO', devuelta_en = now(),
                       devolucion_ref = ?, motivo_devolucion = 'OTRO' WHERE id = ?""",
                referencia,
                orden);
    }
}
