package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Condicion 181 · lo que tarda otro servicio gasta el mismo plazo: pasado, la transferencia no se confirma tarde. */
@TestPropertySource(properties = "aportaya.plazo-del-pedido=PT1.5S")
class CU12TopeDeDuracionTest extends BaseDeTransferenciaConfirmada {

    @Test
    @DisplayName(
            "compensa · grupos contesta cuando ya vencio: «no sabemos todavia», no se movio nada y el codigo sigue sirviendo con la misma clave")
    void otroServicioLento() {
        UUID clave = UUID.randomUUID();
        String codigo = evidencia(destino(), "40.00", clave, UUID.randomUUID());
        otros.tarda(COMPANERO, 2_000);

        var r = transferir("40.00", clave, codigo);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(503);
        assertThat(r.codigo()).isEqualTo("AP-CU00-04");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(consumidas()).isZero();

        otros.tarda(COMPANERO, 0);
        assertThat(transferir("40.00", clave, codigo).estado()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }
}
