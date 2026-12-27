package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-28 · el banco devuelve un pago y de la misma orden hay otros intentos. Mientras de alguno no se sepa si pago, la entrega no se
 * libera: se podria pagar dos veces. PostgreSQL y rol reales; el banco es un doble declarado.
 */
class CU28DevolucionConIntentosTest extends EscenarioDeDevolucion {

    private void intento(UUID orden, int numero, String resultado) {
        dslFixtura.execute(
                """
                INSERT INTO entregas.intento_desembolso
                    (id, orden_desembolso_id, numero_intento, iniciado_en, finalizado_en, resultado, codigo_error)
                VALUES (gen_random_uuid(), ?, ?, now(), now(), ?, ?)""",
                orden,
                numero,
                resultado,
                "TIMEOUT".equals(resultado) ? "TIMEOUT" : null);
    }

    /** El unico intento de la orden quedo sin respuesta: puede haber pagado. */
    private void sinRespuesta(UUID orden) {
        dslFixtura.execute(
                "UPDATE entregas.intento_desembolso SET resultado = 'TIMEOUT', codigo_error = 'TIMEOUT', finalizado_en = now() WHERE orden_desembolso_id = ?",
                orden);
    }

    private String intentos(UUID orden) {
        return texto(
                "SELECT string_agg(resultado, ',' ORDER BY numero_intento) FROM entregas.intento_desembolso WHERE orden_desembolso_id = ?",
                orden);
    }

    private void nadaSeLibero(Caso c) {
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
        assertThat(eventos("entregas.entrega_reversada")).isZero();
        assertThat(eventos("entregas.turno_devuelto")).isZero();
        assertThat(incidencias(c)).isPositive();
        assertThatThrownBy(() -> emitida(c)).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName(
            "Dada una entrega confirmada con otro intento sin desenlace · Cuando el banco devuelve el pago · Entonces no se libera y queda una sola incidencia crítica")
    void confirmadaConOtroIntento() {
        for (String abierto : new String[] {"TIMEOUT", "PENDIENTE"}) {
            Caso c = caso(true, true);
            UUID orden = emitida(c);
            pago(orden, "PAGO-I1-" + abierto);
            intento(orden, 9, abierto);

            devolucion(orden, "DEV-I1-" + abierto, "CUENTA_CERRADA", "6000.00");
            devolucion(orden, "DEV-I1-" + abierto, "CUENTA_CERRADA", "6000.00");

            assertThat(estadoDeLaOrden(orden)).isEqualTo("ACREDITADA");
            assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");
            assertThat(incidencias(c)).isEqualTo(1);
            nadaSeLibero(c);

            // Con ese intento aclarado, el mismo aviso del banco se aplica.
            dslFixtura.execute(
                    "UPDATE entregas.intento_desembolso SET resultado = 'FALLIDO', codigo_error = 'CUENTA_CERRADA' WHERE orden_desembolso_id = ? AND numero_intento = 9",
                    orden);
            devolucion(orden, "DEV-I1-" + abierto, "CUENTA_CERRADA", "6000.00");
            assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
            assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
            limpiar();
        }
    }

    @Test
    @DisplayName(
            "rechaza en la base: R-DES-10, una orden acreditada con un intento sin desenlace no pasa a devuelta, ni una sin confirmar con más de uno")
    void laBaseLoSostiene() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        pago(orden, "PAGO-I2");
        intento(orden, 9, "TIMEOUT");
        assertThatThrownBy(() -> devolverEnLaBase(orden)).hasMessageContaining("R-DES-10");

        Caso otro = caso(true, true);
        UUID enVuelo = emitida(otro);
        intento(enVuelo, 9, "TIMEOUT");
        assertThatThrownBy(() -> devolverEnLaBase(enVuelo)).hasMessageContaining("R-DES-10");
    }

    private void devolverEnLaBase(UUID orden) {
        dslFixtura.execute(
                """
                UPDATE entregas.orden_desembolso SET estado = 'DEVUELTA_POR_BANCO', devuelta_en = now(),
                       devolucion_ref = 'DEV-BASE-' || id, motivo_devolucion = 'OTRO' WHERE id = ?""",
                orden);
    }

    @Test
    @DisplayName(
            "Dada una orden retenida con un pago informado y otro intento sin desenlace · Cuando el banco devuelve ese pago · Entonces sigue RETENIDA con sus incidencias abiertas")
    void retenidaConPagoInformado() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        intento(orden, 2, "TIMEOUT");
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET bloqueada_hasta = now() + interval '1 day' WHERE id = ?",
                c.cuentaId());
        pago(orden, "PAGO-I3");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");
        assertThat(intentos(orden)).isEqualTo("EXITOSO,TIMEOUT");
        int antes = incidencias(c);

        devolucion(orden, "DEV-I3", "CUENTA_CERRADA", "6000.00");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");
        assertThat(incidencias(c)).as("la que habia y la de la devolucion").isEqualTo(antes + 1);
        assertThat(eventos("entregas.desembolso_devuelto")).isZero();
        assertThat(intentos(orden)).isEqualTo("EXITOSO,TIMEOUT");
    }

    @Test
    @DisplayName(
            "Dado un intento sin respuesta · Cuando el proveedor confirma tarde ese pago · Entonces se cierra ESE intento y la devolución que sigue se aplica")
    void confirmacionTardiaYDevolucion() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        sinRespuesta(orden);

        pago(orden, "PAGO-I4");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("ENTREGADA");
        assertThat(intentos(orden)).isEqualTo("EXITOSO");

        devolucion(orden, "DEV-I4", "CUENTA_CERRADA", "6000.00");
        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
        assertThat(eventos("entregas.entrega_reversada")).isEqualTo(1);
        assertThat(incidencias(c)).isZero();
    }

    @Test
    @DisplayName(
            "fuera de orden: la devolución y después la confirmación tardía del único intento: no se acredita y ese intento queda cerrado")
    void devolucionYConfirmacionTardia() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        sinRespuesta(orden);

        devolucion(orden, "DEV-I5", "CUENTA_CERRADA", "6000.00");
        pago(orden, "PAGO-I5");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(intentos(orden)).isEqualTo("FALLIDO");
        assertThat(eventos("entregas.desembolso_acreditado")).isZero();
        assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
        assertThat(incidencias(c)).isZero();
    }

    @Test
    @DisplayName(
            "fuera de orden: con otro intento sin desenlace, la devolución y la confirmación tardía en cualquier orden no liberan la entrega")
    void losDosOrdenesConOtroIntento() {
        for (boolean primeroElPago : new boolean[] {true, false}) {
            Caso c = caso(true, true);
            UUID orden = emitida(c);
            sinRespuesta(orden);
            intento(orden, 2, "TIMEOUT");
            String sufijo = "-I6-" + primeroElPago;
            if (primeroElPago) {
                pago(orden, "PAGO" + sufijo);
                devolucion(orden, "DEV" + sufijo, "CUENTA_CERRADA", "6000.00");
            } else {
                devolucion(orden, "DEV" + sufijo, "CUENTA_CERRADA", "6000.00");
                pago(orden, "PAGO" + sufijo);
                assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");
            }
            assertThat(estadoDeLaOrden(orden)).isIn("ACREDITADA", "RETENIDA");
            assertThat(intentos(orden)).as("uno se aclaro, del otro no se sabe").contains("EXITOSO", "TIMEOUT");
            nadaSeLibero(c);
            limpiar();
        }
    }

    @Test
    @DisplayName(
            "Dada una orden agotada sin desenlace que el banco devolvió · Cuando llega la confirmación tardía · Entonces no se da por entregada: puede ser la plata que volvió")
    void agotadaDevueltaYConfirmada() {
        Caso c = caso(true, true);
        UUID orden = emitida(c);
        for (int i = 0; i < 4; i++) {
            noContesta(orden);
        }
        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");

        devolucion(orden, "DEV-I7", "CUENTA_CERRADA", "6000.00");
        pago(orden, "PAGO-I7");

        assertThat(estadoDeLaOrden(orden)).isEqualTo("RETENIDA");
        assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
        assertThat(eventos("entregas.desembolso_acreditado")).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM entregas.incidencia_entrega WHERE entrega_id = ? AND tipo = 'DESEMBOLSO_RECHAZADO' AND estado = 'ABIERTA'",
                        c.entregaId()))
                .isEqualTo(1);
        nadaSeLibero(c);
    }

    @Test
    @DisplayName(
            "concurrencia: la devolución y la confirmación tardía a la vez terminan igual que en fila: devuelta, y lo asentado se deshace")
    void lasDosALaVez() {
        for (int i = 0; i < 6; i++) {
            Caso c = caso(true, true);
            UUID orden = emitida(c);
            sinRespuesta(orden);
            String n = "-I8-" + i;
            Stream.of(
                            CompletableFuture.runAsync(() -> pago(orden, "PAGO" + n)),
                            CompletableFuture.runAsync(
                                    () -> devolucion(orden, "DEV" + n, "CUENTA_CERRADA", "6000.00")))
                    .toList()
                    .forEach(CompletableFuture::join);

            assertThat(estadoDeLaOrden(orden)).isEqualTo("DEVUELTA_POR_BANCO");
            assertThat(estadoDeLaEntrega(c)).isEqualTo("AUTORIZADA");
            assertThat(eventos("entregas.desembolso_devuelto")).isEqualTo(1);
            assertThat(eventos("entregas.entrega_reversada"))
                    .as("un contra-asiento por cada asiento, ni mas ni menos")
                    .isEqualTo(eventos("entregas.desembolso_acreditado"));
            assertThat(incidencias(c)).isZero();
            limpiar();
        }
    }
}
