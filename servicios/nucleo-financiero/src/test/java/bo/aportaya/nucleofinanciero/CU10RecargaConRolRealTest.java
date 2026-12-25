package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.puertos.SimuladorDePagoDeRecarga;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.VerificadorDeFirmaWebhook;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** CU-10 · recargar por HTTP con el rol REAL del servicio y la simulacion de prueba: lo propio si, lo ajeno no. */
class CU10RecargaConRolRealTest extends BaseConRolReal {

    private static final String SECRETO = "secreto-sintetico-de-la-prueba-de-avisos";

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

    @Autowired
    private SimuladorDePagoDeRecarga pasarela;

    @DynamicPropertySource
    static void avisos(DynamicPropertyRegistry registro) {
        registro.add("RECARGA_AVISOS_PROVEEDOR", () -> "SINTETICA");
        registro.add("RECARGA_AVISOS_SECRETO", () -> SECRETO);
    }

    private int avisar(String orden, String secreto) throws Exception {
        String cuerpo = "{\"referencia\":\"" + orden + "\"}";
        String hora = String.valueOf(Instant.now().getEpochSecond());
        return mvc.perform(post("/billetera/avisos-de-recarga/{proveedorCodigo}", "SINTETICA")
                        .contentType("text/plain")
                        .header("X-Timestamp", hora)
                        .header("X-Firma", VerificadorDeFirmaWebhook.firmar(hora, cuerpo, secreto))
                        .content(cuerpo))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    @Test
    @DisplayName(
            "rls · la pasarela avisa sin sesion y con el rol real: acredita una vez; con otra firma, 401 y nada cambia")
    void avisoDeLaPasarela() throws Exception {
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        String orden = pedir(persona, billetera, UUID.randomUUID())
                .json()
                .path("ordenRecargaId")
                .asText();

        assertThat(avisar(orden, SECRETO)).as("todavia no la pago").isEqualTo(503);
        pasarela.marcarPagado(UUID.fromString(orden), Dinero.de("50.00", Moneda.BOB));
        assertThat(avisar(orden, "otro-secreto-que-no-es-el-de-la-pasarela")).isEqualTo(401);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        assertThat(avisar(orden, SECRETO)).isEqualTo(204);
        assertThat(avisar(orden, SECRETO)).isEqualTo(204);
        assertThat(saldos(billetera)).isEqualTo("1050.00/0.00");
    }
}
