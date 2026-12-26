package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.SituacionContable;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-192 · solo una transferencia puede ir de una cuenta del plan a ella misma. */
class CU192UnaSolaCuentaTest extends BaseDelLibro {

    @Test
    @DisplayName(
            "Dada una recarga cuyo asiento entra y sale de la misma cuenta · Cuando se controla · Entonces no coincide, porque la plata nunca llegó a la custodia · Y una transferencia sí puede ser de una sola cuenta")
    void unaSolaCuenta() {
        String usuarios = FixturaDeEspejo.actual().codigoSaldoUsuarios();
        String[] dentroDeUna = {usuarios + "|100.00|0.00|BOB", usuarios + "|0.00|100.00|BOB"};
        for (String tipo : new String[] {"RECARGA", "RETIRO"}) {
            UUID mal = movimiento(
                    tipo,
                    "ORDEN_" + tipo,
                    UUID.randomUUID(),
                    "100.00",
                    "BOB",
                    asiento("BILLETERA", UUID.randomUUID(), null, "", dentroDeUna));
            Asentado.exigirQueFalte(dslFixtura, mal, SituacionContable.ASIENTO_NO_COINCIDE);
        }
        UUID bien = movimiento(
                "TRANSFERENCIA_P2P",
                "TRANSFERENCIA_P2P",
                UUID.randomUUID(),
                "100.00",
                "BOB",
                asiento("BILLETERA", UUID.randomUUID(), null, "", dentroDeUna));
        Asentado.exigir(dslFixtura, bien);
        UUID porMenos = movimiento(
                "TRANSFERENCIA_P2P",
                "TRANSFERENCIA_P2P",
                UUID.randomUUID(),
                "90.00",
                "BOB",
                asiento("BILLETERA", UUID.randomUUID(), null, "", dentroDeUna));
        Asentado.exigirQueFalte(dslFixtura, porMenos, SituacionContable.ASIENTO_NO_COINCIDE);
    }

    @Test
    @DisplayName("rechaza una situación que no existe o que no se revisa: 400, no un error nuestro")
    void situacionInexistente() {
        for (String situacion : new String[] {"INVENTADA", "ASENTADA", "sin_asiento"}) {
            assertThat(libro("control/movimientos-por-revisar" + PERIODO + "&situacion=" + situacion)
                            .estado())
                    .as(situacion)
                    .isEqualTo(400);
        }
    }
}
