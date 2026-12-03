package bo.aportaya.identidad.contrato;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-22 (EJEC-13) · Los actos de dinero que identidad sabe firmar son EXACTAMENTE los que exigen sus consumidores
 * (entregas 2.6.0 y nucleo 1.7.0, EJEC-10 @ 93fccb49), cada uno con la audiencia de su servicio. Un acto que un
 * consumidor exige y identidad no conoce deja ese acto sin firma posible (el hueco de ANULAR_DESEMBOLSO).
 */
class ActosDeDineroDeLosConsumidoresTest {

    @Test
    @DisplayName("R10-22 · la lista de actos de dinero de identidad es exactamente la que exigen entregas y nucleo")
    void mismosActosQueLosConsumidores() {
        var conMonto = new java.util.HashMap<>(VerificadoresDeReferencia.ACTOS_DE_LOS_CONSUMIDORES);
        VerificadoresDeReferencia.ACTOS_SIN_MONTO_DE_LOS_CONSUMIDORES.keySet().forEach(conMonto::remove);
        assertThat(AtaduraDeEvidencia.actosDeDinero()).containsExactlyInAnyOrderEntriesOf(conMonto);
    }

    @Test
    @DisplayName(
            "R10-26 · los actos SIN plata que identidad firma son exactamente los que entregas exige sin monto (P-25)")
    void mismosActosSinDineroQueLosConsumidores() {
        assertThat(AtaduraDeEvidencia.actosSinDinero())
                .containsExactlyInAnyOrderEntriesOf(VerificadoresDeReferencia.ACTOS_SIN_MONTO_DE_LOS_CONSUMIDORES);
        var deIdentidad = new java.util.HashMap<>(AtaduraDeEvidencia.actosDeDinero());
        deIdentidad.putAll(AtaduraDeEvidencia.actosSinDinero());
        assertThat(deIdentidad)
                .as("todo acto que un consumidor exige tiene emisor, y ninguno esta en las dos listas")
                .hasSize(AtaduraDeEvidencia.actosDeDinero().size()
                        + AtaduraDeEvidencia.actosSinDinero().size())
                .containsExactlyInAnyOrderEntriesOf(VerificadoresDeReferencia.ACTOS_DE_LOS_CONSUMIDORES);
    }
}
