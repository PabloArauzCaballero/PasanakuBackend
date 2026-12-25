package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * CU-12 · el rescate de una persona nunca sale del capital de otra (P0 de T2, R-BIL-39), por HTTP y con el rol real de la base:
 * dos personas invierten 1000 y la primera pide 1005,63.
 */
class CU12RescateDeOtroTest extends BaseConRolReal {

    private UUID otra;
    private UUID suBilletera;
    private UUID ordenDePersona;
    private UUID ordenDeOtra;

    @BeforeEach
    void dosInversiones() throws Exception {
        new FixturaDeSistema(dslFixtura, fixtura).custodiaDeInversion("BOB");
        otra = fixtura.usuario();
        suBilletera = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(suBilletera, new BigDecimal("1000.00"));
        ordenDePersona = invertir(persona, billetera, "1000.00");
        ordenDeOtra = invertir(otra, suBilletera, "1000.00");
    }

    private Http hacer(UUID quien, MockHttpServletRequestBuilder pedido, String cuerpo, String... permisos)
            throws Exception {
        var r = mvc.perform(pedido.contentType("application/json")
                        .content(cuerpo)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(Sesiones.de(
                                quien,
                                permisos.length > 0 ? "BACKOFFICE" : "PARTICIPANTE",
                                permisos.length > 0 ? permisos : new String[] {"BILLETERA_OPERAR"})))
                .andReturn()
                .getResponse();
        return new Http(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8));
    }

    private UUID invertir(UUID quien, UUID cuenta, String monto) throws Exception {
        UUID orden = UUID.randomUUID();
        var retencion = hacer(
                quien,
                post("/billetera/retenciones"),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"motivo":"INVERSION_VOLUNTARIA",
                 "referenciaTipo":"ORDEN_INVERSION","referenciaId":"%s"}"""
                        .formatted(cuenta, monto, orden));
        assertThat(retencion.estado()).as(retencion.crudo()).isEqualTo(201);
        var debito = hacer(
                UUID.randomUUID(),
                post("/billetera/inversiones/debitos"),
                """
                {"retencionId":"%s","monto":{"monto":"%s","moneda":"BOB"}}"""
                        .formatted(retencion.json().path("retencionId").asText(), monto),
                "SERVICIO_INVERSIONES");
        assertThat(debito.estado()).as(debito.crudo()).isEqualTo(200);
        return orden;
    }

    private Http rescatar(UUID cuenta, String monto, UUID orden) throws Exception {
        String deLaOrden = orden == null ? "" : ",\"ordenInversionId\":\"" + orden + "\"";
        return hacer(
                UUID.randomUUID(),
                post("/billetera/inversiones/acreditaciones"),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"referenciaId":"%s"%s}"""
                        .formatted(cuenta, monto, UUID.randomUUID(), deLaOrden),
                "SERVICIO_INVERSIONES");
    }

    @Test
    @DisplayName(
            "Dadas dos personas con 1000 invertidos cada una · Cuando se rescatan 1005,63 de la primera · Entonces se rechaza con AP-CU12-18 · Y cada una cobra sus 1000")
    void nadieCobraDelCapitalDeOtro() throws Exception {
        assertThat(rescatar(billetera, "1005.63", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");

        assertThat(rescatar(billetera, "1000.00", ordenDePersona).estado()).isEqualTo(200);
        assertThat(rescatar(suBilletera, "1000.00", ordenDeOtra).estado()).isEqualTo(200);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(saldos(suBilletera)).isEqualTo("1000.00/0.00");
        assertThat(rescatar(billetera, "0.01", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
    }

    @Test
    @DisplayName(
            "rechaza · sin decir de qué inversión sale, con una que no existe o hacia la billetera de otra persona: AP-CU12-17")
    void inversionQueNoEsSuya() throws Exception {
        assertThat(rescatar(billetera, "10.00", null).codigo()).isEqualTo("AP-CU12-17");
        assertThat(rescatar(billetera, "10.00", UUID.randomUUID()).codigo()).isEqualTo("AP-CU12-17");
        assertThat(rescatar(billetera, "10.00", ordenDeOtra).codigo()).isEqualTo("AP-CU12-17");
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");
    }
}
