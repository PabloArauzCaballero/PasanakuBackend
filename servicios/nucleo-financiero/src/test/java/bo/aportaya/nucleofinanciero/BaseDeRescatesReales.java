package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Dos personas con 1000 invertidos cada una, por HTTP y con el rol real de la base: lo comun de las pruebas de R-BIL-39. */
abstract class BaseDeRescatesReales extends BaseConRolReal {

    protected UUID otra;
    protected UUID suBilletera;
    protected UUID ordenDePersona;
    protected UUID ordenDeOtra;

    @BeforeEach
    void dosInversiones() throws Exception {
        new FixturaDeSistema(dslFixtura, fixtura).custodiaDeInversion("BOB");
        otra = fixtura.usuario();
        suBilletera = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(suBilletera, new BigDecimal("1000.00"));
        ordenDePersona = invertir(persona, billetera, "1000.00");
        ordenDeOtra = invertir(otra, suBilletera, "1000.00");
    }

    protected Http hacer(UUID quien, MockHttpServletRequestBuilder pedido, String cuerpo, String... permisos)
            throws Exception {
        var r = mvc.perform(pedido.contentType("application/json")
                        .content(cuerpo)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .with(Sesiones.enSesion(
                                quien,
                                UUID.randomUUID(),
                                permisos.length > 0 ? "BACKOFFICE" : "PARTICIPANTE",
                                permisos.length > 0 ? permisos : new String[] {"BILLETERA_OPERAR"})))
                .andReturn()
                .getResponse();
        return new Http(r.getStatus(), r.getContentAsString(StandardCharsets.UTF_8));
    }

    protected UUID invertir(UUID quien, UUID cuenta, String monto) throws Exception {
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

    protected Http rescatar(UUID cuenta, String monto, UUID orden) throws Exception {
        String deLaOrden = orden == null ? "" : ",\"ordenInversionId\":\"" + orden + "\"";
        return hacer(
                UUID.randomUUID(),
                post("/billetera/inversiones/acreditaciones"),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"referenciaId":"%s"%s}"""
                        .formatted(cuenta, monto, UUID.randomUUID(), deLaOrden),
                "SERVICIO_INVERSIONES");
    }
}
