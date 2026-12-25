package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * CU-13 / CU-12 · los dos interruptores apagados, con los nombres de variable del compose de TEST: la {@code publicidad} y la
 * app que todavia no confirman siguen andando. Encendidos, lo mismo se rechaza ({@link CU13CompraConfirmadaTest}, {@link
 * CU12TransferenciaConfirmadaTest}). Rol real; publicidad y grupos son dobles declarados.
 */
@TestPropertySource(properties = {"COMPRA_EXIGIR_SEGUNDO_FACTOR=false", "TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR=false"})
class CU13ConvivenciaSinConfirmarTest extends BaseConRolReal {

    private final UUID compra = UUID.randomUUID();

    private Http retener(UUID clave, String confirmacion) {
        return enviar(
                persona,
                post("/billetera/retenciones"),
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"60.00","moneda":"BOB"},"motivo":"COMPRA_A_ALIADO",
                 "referenciaTipo":"COMPRA_A_ALIADO","referenciaId":"%s","expiraEn":"2030-01-01T00:00:00Z",
                 "socioComercialId":"%s"%s}"""
                        .formatted(billetera, compra, compra, confirmacion));
    }

    @Test
    @DisplayName("reintento · la compra sin confirmacionDeCompra se acepta, y repetirla devuelve la misma retencion")
    void compraSinConfirmar() {
        UUID clave = UUID.randomUUID();
        var primera = retener(clave, "");
        var segunda = retener(clave, "");

        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(201);
        assertThat(segunda.json().path("retencionId"))
                .isEqualTo(primera.json().path("retencionId"));
        assertThat(saldos(billetera)).isEqualTo("940.00/60.00");
    }

    @Test
    @DisplayName("rechaza · apagado perdona que falte, no que este mal: inventada AP-CU13-13, incompleta 400")
    void malConfirmada() {
        String cual = ",\"confirmacionDeCompra\":{\"publicacionId\":\"" + UUID.randomUUID() + "\",\"claveDeCompra\":\"c\"";

        assertThat(retener(UUID.randomUUID(), cual + ",\"evidenciaMfa\":\"inventada\"}")
                        .codigo())
                .isEqualTo("AP-CU13-13");
        assertThat(retener(UUID.randomUUID(), cual + "}").estado()).isEqualTo(400);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("cuadre · la transferencia sin evidencia se acepta y mueve el importe una vez")
    void transferenciaSinConfirmar() {
        UUID recibe = fixtura.usuario();
        UUID suya = fixtura.billetera(recibe, "ESTANDAR", BigDecimal.ZERO);
        otros.contesta(
                "/grupos/participantes/resolver-alias", 200, "{\"existe\":true,\"usuarioId\":\"" + recibe + "\"}");

        var hecha = enviar(
                persona,
                post("/billetera/transferencias"),
                UUID.randomUUID(),
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                 "monto":{"monto":"40.00","moneda":"BOB"},"concepto":"Almuerzo"}"""
                        .formatted(billetera));

        assertThat(hecha.estado()).as(hecha.crudo()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(saldos(suya)).isEqualTo("40.00/0.00");
    }
}
