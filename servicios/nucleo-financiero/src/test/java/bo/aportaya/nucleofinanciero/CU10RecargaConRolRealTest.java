package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-10 · recargar por HTTP con el rol REAL del servicio y la simulacion de prueba: lo propio si, lo ajeno no. */
class CU10RecargaConRolRealTest extends BaseConRolReal {

    private Http pedir(UUID quien, UUID cuenta, UUID clave) {
        return enviar(
                quien,
                "/billetera/recargas",
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"50.00","moneda":"BOB"},"medio":"QR"}"""
                        .formatted(cuenta));
    }

    private Http pagar(UUID quien, UUID orden) {
        return enviar(quien, "/recargas-de-prueba/" + orden + "/pago", UUID.randomUUID(), "{}");
    }

    @Test
    @DisplayName("rls · con svc_nucleo_financiero la persona recarga su billetera una vez; otra no la ve ni la paga")
    void recarga() {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        UUID otra = fixtura.usuario();
        fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);
        UUID clave = UUID.randomUUID();

        var pedida = pedir(persona, billetera, clave);

        assertThat(pedida.estado()).as(pedida.crudo()).isEqualTo(201);
        UUID orden = UUID.fromString(pedida.json().path("ordenRecargaId").asText());
        assertThat(pedir(persona, billetera, clave).json().path("ordenRecargaId"))
                .isEqualTo(pedida.json().path("ordenRecargaId"));
        assertThat(pagar(otra, orden).estado()).isIn(404, 422);
        assertThat(pedir(otra, billetera, UUID.randomUUID()).estado()).isEqualTo(422);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        assertThat(pagar(persona, orden).estado()).isEqualTo(200);
        pagar(persona, orden);

        assertThat(saldos(billetera)).isEqualTo("1050.00/0.00");
    }
}
