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
        assertThat(AtaduraDeEvidencia.actosDeDinero())
                .containsExactlyInAnyOrderEntriesOf(VerificadoresDeReferencia.ACTOS_DE_LOS_CONSUMIDORES);
    }
}
