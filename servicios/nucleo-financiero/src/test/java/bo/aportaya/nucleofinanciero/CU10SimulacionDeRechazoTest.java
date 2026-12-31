package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-10 · lo que deja escrito el rechazo de una recarga ajena por el proveedor de PRUEBA, y quien no puede pedirlo. */
class CU10SimulacionDeRechazoTest extends BaseDeSimulacionDeOperacion {

    @Test
    @DisplayName("reintento · rechazar dos veces emite un solo aviso y la bitacora dice que se contesto y por quien")
    void unSoloAvisoConSuRastro() {
        UUID orden = recargaPedida("150.00");
        for (int i = 0; i < 2; i++) {
            var r = rechazarRecarga(operador, orden, RECARGAS);
            assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        }

        assertThat(avisosDeRechazo(orden)).isEqualTo(1);
        assertThat(bitacora(orden)).startsWith(operador + " RECHAZO_PEDIDO true", operador + " RECHAZADA true");
    }

    @Test
    @DisplayName(
            "rechaza · una ya acreditada no emite aviso, y el rastro dice que se pidio pero no que quedo rechazada")
    void acreditadaSinAviso() {
        UUID orden = recargaPedida("150.00");
        assertThat(acreditar(operador, orden, RECARGAS).estado()).isEqualTo(200);

        assertThat(rechazarRecarga(operador, orden, RECARGAS).estado()).isEqualTo(422);

        assertThat(avisosDeRechazo(orden)).isZero();
        assertThat(bitacora(orden)).noneMatch(linea -> linea.contains(" RECHAZADA "));
    }

    @Test
    @DisplayName("rechaza · sin el permiso de recargas es 403, la orden sigue pendiente y no queda rastro de respuesta")
    void sinPermiso() {
        UUID orden = recargaPedida("150.00");

        assertThat(rechazarRecarga(operador, orden, RETIROS).estado()).isEqualTo(403);

        assertThat(estadoDeLaRecarga(orden)).isEqualTo("PENDIENTE");
        assertThat(bitacora(orden)).isEmpty();
        assertThat(avisosDeRechazo(orden)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · la recarga que el proveedor de prueba rechaza queda cerrada: ni saldo, ni asiento, ni cobro despues")
    void recargaRechazada() {
        UUID orden = recargaPedida("150.00");
        String antes = saldos(billetera);
        for (int i = 0; i < 2; i++) {
            var r = rechazarRecarga(operador, orden, RECARGAS);
            assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
            assertThat(r.json().path("estado").asText()).isEqualTo("RECHAZADA");
        }

        assertThat(estadoDeLaRecarga(orden)).isEqualTo("RECHAZADA");
        assertThat(acreditar(operador, orden, RECARGAS).estado()).isEqualTo(422);
        assertThat(saldos(billetera)).isEqualTo(antes);
        assertThat(transaccionDe("orden_recarga", orden)).isNull();
        assertThat(ordenes(recargas(RECARGAS))).isEmpty();
    }

    @Test
    @DisplayName("rechaza · una recarga ya acreditada no se puede rechazar, ni la propia")
    void acreditadaNoSeRechaza() {
        UUID acreditada = recargaPedida("150.00");
        assertThat(acreditar(operador, acreditada, RECARGAS).estado()).isEqualTo(200);
        assertThat(rechazarRecarga(operador, acreditada, RECARGAS).estado()).isEqualTo(422);
        assertThat(estadoDeLaRecarga(acreditada)).isEqualTo("ACREDITADA");
        assertThat(saldos(billetera)).isEqualTo("1150.00/0.00");
        UUID propia = recargaPedida("20.00");
        assertThat(rechazarRecarga(persona, propia, RECARGAS).codigo()).isEqualTo("AP-CU10-11");
        assertThat(estadoDeLaRecarga(propia)).isEqualTo("PENDIENTE");
    }

    private static int avisosDeRechazo(UUID orden) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE agregado_id = ? AND tipo = 'nucleo_financiero.recarga_rechazada'",
                        orden)
                .get(0, Integer.class);
    }
}
