package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 286 · el aviso es de transferir. Pagar con QR comparte el caso de uso y no puede confirmar: ahi no aparece. */
class CU12PagoPorQrIgualTest extends BaseDeNegocioPorQr {

    @Test
    @DisplayName("compensa · pagar dos veces lo mismo con el QR fijo de una persona sigue saliendo las dos veces")
    void elQrNoCambia() {
        UUID quienCobra = fixtura.usuario();
        UUID suBilletera = fixtura.billetera(quienCobra, "ESTANDAR", BigDecimal.ZERO);
        var emitido = enviar(
                quienCobra,
                "/billetera/qr",
                null,
                "{\"cuentaBilleteraId\":\"" + suBilletera + "\",\"modalidad\":\"ESTATICO\"}");
        String contenido = emitido.json().path("contenido").asText();
        UUID destino = destinoDe(contenido);

        for (int vez = 0; vez < 2; vez++) {
            UUID clave = UUID.randomUUID();
            String huella = new LigaduraDeRetiro(
                            Proposito.PAGO_QR, billetera, destino, EscenarioDeRetiro.bob("30.00"), clave.toString())
                    .huella();
            var pagado = pagarCon(
                    persona,
                    billetera,
                    contenido,
                    "30.00",
                    clave,
                    identidad.ligada("PAGO_QR", persona, UUID.randomUUID(), huella));
            assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        }
        assertThat(saldos(billetera)).isEqualTo("940.00/0.00");
        assertThat(saldos(suBilletera)).isEqualTo("60.00/0.00");
    }
}
