package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-174 · por HTTP, con el rol REAL del servicio: se registra, Tesoreria la ve y dos personas la resuelven. */
class CU174ConRolRealTest extends BaseConRolReal {

    @DynamicPropertySource
    static void cuentas(DynamicPropertyRegistry registro) {
        registro.add("CUENTA_LOGICA_PAGOS_POR_APLICAR_BOB", () -> FixturaDeEspejo.actual()
                .codigoPorAplicar());
    }

    private Http comoTesoreria(UUID quien, MockHttpServletRequestBuilder operacion, String cuerpo) {
        try {
            var r = mvc.perform(operacion
                            .contentType("application/json")
                            .content(cuerpo)
                            .header("Idempotency-Key", UUID.randomUUID())
                            .with(Sesiones.enSesion(quien, UUID.randomUUID(), "TESORERIA", "TESORERIA_OPERAR")))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** La pide con el tope libre y la paga cuando el tope ya no la admite. */
    private UUID cobradaSinAcreditar() {
        var pedida = enviar(
                persona,
                post("/billetera/recargas"),
                UUID.randomUUID(),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"50.00","moneda":"BOB"},"medio":"QR"}"""
                        .formatted(billetera));
        assertThat(pedida.estado()).as(pedida.crudo()).isEqualTo(201);
        String orden = pedida.json().path("ordenRecargaId").asText();
        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET monto_maximo = 10 WHERE concepto = 'RECARGA'");
        var pago = enviar(persona, post("/recargas-de-prueba/" + orden + "/pago"), UUID.randomUUID(), "{}");
        assertThat(pago.estado()).as(pago.crudo()).isEqualTo(422);
        assertThat(pago.crudo()).contains("Recibimos el pago");
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.recarga_sin_acreditar WHERE orden_recarga_id = ?",
                UUID.fromString(orden));
    }

    private String proponer(UUID quien, UUID recarga, String accion) {
        var r = comoTesoreria(
                quien,
                post("/billetera/recargas-sin-acreditar/{id}/resoluciones", recarga),
                "{\"accion\":\"%s\",\"motivo\":\"Lo confirme con el extracto del banco\"}".formatted(accion));
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("id").asText();
    }

    @Test
    @DisplayName("rls · con svc_nucleo_financiero Tesoreria ve la recarga cobrada y dos personas la acreditan")
    void seResuelveConElRolReal() {
        fixtura.tipoDeCambioDeHoy();
        dslFixtura.execute("DELETE FROM catalogo.limite_operativo_billetera WHERE concepto = 'RECARGA'");
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        UUID recarga = cobradaSinAcreditar();
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();

        assertThat(pedir(persona, get("/billetera/recargas-sin-acreditar")).estado())
                .as("la persona no ve la bandeja")
                .isEqualTo(403);
        assertThat(comoTesoreria(ana, get("/billetera/recargas-sin-acreditar"), "")
                        .crudo())
                .contains(recarga.toString());

        String rechazada = proponer(ana, recarga, "ANULAR");
        assertThat(comoTesoreria(
                                beto,
                                post("/billetera/recargas-sin-acreditar/resoluciones/{id}/rechazo", rechazada),
                                "{\"motivo\":\"El extracto si la muestra\"}")
                        .estado())
                .isEqualTo(204);

        String propuesta = proponer(ana, recarga, "ACREDITAR");
        var aprobacion = "/billetera/recargas-sin-acreditar/resoluciones/{id}/aprobacion";
        assertThat(comoTesoreria(ana, post(aprobacion, propuesta), "").codigo()).isEqualTo("AP-CU174-03");
        assertThat(comoTesoreria(beto, post(aprobacion, propuesta), "").codigo())
                .isEqualTo("AP-CU174-04");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        dslFixtura.execute(
                "UPDATE catalogo.limite_operativo_billetera SET monto_maximo = 10000 WHERE concepto = 'RECARGA'");
        var hecha = comoTesoreria(
                beto, post("/billetera/recargas-sin-acreditar/resoluciones/{id}/aprobacion", propuesta), "");
        assertThat(hecha.estado()).as(hecha.crudo()).isEqualTo(204);
        assertThat(saldos(billetera)).isEqualTo("1050.00/0.00");
    }
}
