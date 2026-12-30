package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** CU-245 · quien no puede cerrar una restitucion y que pedidos no se aceptan, por HTTP y tambien contra la base. */
@TestPropertySource(properties = "RESTITUCION_ASUMIR_PERDIDA_HABILITADO=true")
class CU245RechazosTest extends BaseDeRestituciones {

    @Test
    @DisplayName(
            "rechaza por R-BIL-62: quien lo pidio no lo autoriza, y quien participo en el reverso no lo pide ni lo firma")
    void dosPersonasDistintas() {
        String acto = pedido(cobro("RECUPERADA", "100.00", "recibo 1-" + reverso));

        assertThat(autorizarActo(pide, acto).codigo()).isEqualTo("AP-CU245-04");
        assertThat(autorizarActo(autorizoElReverso, acto).codigo()).isEqualTo("AP-CU245-04");
        assertThat(rechazarActo(autorizoElReverso, acto, MOTIVO).codigo()).isEqualTo("AP-CU245-04");
        assertThat(autorizarActo(persona, acto).codigo())
                .as("la billetera es suya")
                .isEqualTo("AP-CU14-08");
        assertThat(asientosDe(acto)).isZero();

        assertThat(rechazarActo(pide, acto, MOTIVO).estado())
                .as("quien pidio lo retira")
                .isEqualTo(200);
        assertThat(pedirActo(autorizoElReverso, UUID.randomUUID(), cobro("PAGO", "1.00", "x-" + reverso))
                        .codigo())
                .isEqualTo("AP-CU245-04");
        assertThat(pedirActo(persona, UUID.randomUUID(), cobro("PAGO", "1.00", "x-" + reverso))
                        .codigo())
                .isEqualTo("AP-CU14-08");
        assertThat(falta()).isEqualTo("100.00");
    }

    @Test
    @DisplayName("rechaza · sin el permiso de Tesorería no se pide, no se autoriza y no se rechaza: 403 y nada cambia")
    void sinPermiso() {
        String acto = pedido(cobro("RECUPERADA", "100.00", "recibo 2-" + reverso));
        String cuerpo = cobro("PAGO", "1.00", "x-" + reverso);
        for (String permiso : new String[] {"CONTABILIDAD_LIBRO_LEER", "REVERSO_AUTORIZAR", "AUDITORIA_LEER"}) {
            assertThat(enviar(
                                    autoriza,
                                    post("/contabilidad/restituciones/{reversoId}/actos", reverso),
                                    UUID.randomUUID(),
                                    cuerpo,
                                    permiso)
                            .estado())
                    .isEqualTo(403);
            assertThat(enviar(
                                    autoriza,
                                    post("/contabilidad/restituciones/actos/{actoId}/autorizacion", acto),
                                    null,
                                    "",
                                    permiso)
                            .estado())
                    .isEqualTo(403);
            assertThat(enviar(
                                    autoriza,
                                    post("/contabilidad/restituciones/actos/{actoId}/rechazo", acto),
                                    null,
                                    "{\"motivo\":\"" + MOTIVO + "\"}",
                                    permiso)
                            .estado())
                    .isEqualTo(403);
        }
        assertThat(asientosDe(acto)).isZero();
    }

    @Test
    @DisplayName("rechaza por R-BIL-63: ni mas ni menos de lo que falta, y las cuotas suman el acuerdo")
    void importes() {
        LocalDate hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        for (String cuerpo : new String[] {
            cobro("RECUPERADA", "99.99", "a-" + reverso),
            cobro("PAGO", "100.01", "b-" + reverso),
            cuerpo("ASUMIDA", "50.00", "c-" + reverso, ""),
            acuerdo(hoy, hoy.plusDays(9)).replace("\"60.00\"", "\"60.01\"")
        }) {
            var r = pedirActo(pide, UUID.randomUUID(), cuerpo);
            assertThat(r.codigo()).as(cuerpo).isEqualTo("AP-CU245-03");
        }
        assertThat(pedirActo(
                                pide,
                                UUID.randomUUID(),
                                cobro("RECUPERADA", "100.00", "d-" + reverso).replace("BOB", "USD"))
                        .codigo())
                .isEqualTo("AP-CU245-03");
    }

    @Test
    @DisplayName(
            "rechaza · en una moneda sin cuentas definidas no se pide ningun acto, ni un acuerdo, y la lista lo dice")
    void sinCuentasDeContabilidad() {
        LocalDate hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));
        reverso = reverso(movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "100.00", "USD", null), "100.00");
        for (String cuerpo : new String[] {
            cobro("RECUPERADA", "100.00", "a-" + reverso),
            cobro("PAGO", "1.00", "b-" + reverso),
            cuerpo("ASUMIDA", "100.00", "c-" + reverso, ""),
            acuerdo(hoy, hoy.plusDays(9))
        }) {
            assertThat(pedirActo(pide, UUID.randomUUID(), cuerpo.replace("BOB", "USD"))
                            .codigo())
                    .as(cuerpo)
                    .isEqualTo("AP-CU245-05");
        }
        assertThat(laFila().path("sePuedeCobrar").asBoolean()).isFalse();
        assertThat(laFila().path("sePuedeAsumir").asBoolean()).isFalse();
        assertThat(laFila().path("actos")).isEmpty();
    }

    @Test
    @DisplayName("rechaza · datos que faltan o sobran para ese tipo, y un reverso que no dejo nada pendiente")
    void pedidosInvalidos() {
        String futuro = LocalDate.now().plusDays(3).toString();
        for (String cuerpo : new String[] {
            cuerpo("RECUPERADA", "100.00", "a-" + reverso, ""),
            cuerpo("RECUPERADA", "100.00", "a-" + reverso, ",\"recibidoEn\":\"" + futuro + "\""),
            cobro("ASUMIDA", "100.00", "a-" + reverso),
            cuerpo("ACUERDO", "100.00", "a-" + reverso, ",\"toleranciaDias\":5"),
            cuerpo("CORRECCION", "100.00", "a-" + reverso, ""),
            cuerpo("CORRECCION", "100.00", "a-" + reverso, ",\"corrigeId\":\"" + UUID.randomUUID() + "\"")
        }) {
            assertThat(pedirActo(pide, UUID.randomUUID(), cuerpo).codigo())
                    .as(cuerpo)
                    .isEqualTo("AP-CU245-07");
        }
        assertThat(pedirActo(
                                pide,
                                UUID.randomUUID(),
                                cobro("PAGO", "1.00", "a-" + reverso).replace(MOTIVO, "corto"))
                        .estado())
                .isEqualTo(400);
        reverso = UUID.randomUUID();
        assertThat(pedirActo(pide, UUID.randomUUID(), cobro("PAGO", "1.00", "a-" + reverso))
                        .codigo())
                .isEqualTo("AP-CU245-01");
        assertThat(autorizarActo(autoriza, UUID.randomUUID().toString()).codigo())
                .isEqualTo("AP-CU245-02");
    }

    @Test
    @DisplayName("rechaza · la misma constancia no respalda dos pagos, y no hay dos pedidos esperando")
    void constanciaRepetida() {
        hecho(cobro("PAGO", "10.00", "Deposito 77-" + reverso));
        assertThat(pedirActo(pide, UUID.randomUUID(), cobro("PAGO", "10.00", " deposito 77-" + reverso + " "))
                        .codigo())
                .isEqualTo("AP-CU245-06");
        pedido(cobro("PAGO", "10.00", "deposito 78-" + reverso));
        assertThat(pedirActo(pide, UUID.randomUUID(), cobro("PAGO", "10.00", "deposito 79-" + reverso))
                        .codigo())
                .isEqualTo("AP-CU245-02");
    }

    @Test
    @DisplayName(
            "rechaza por R-BIL-62 y R-BIL-63 en la base: no se edita, no se borra, no nace autorizado ni pasa de lo que falta")
    void laBaseLoExige() {
        var acto = hecho(cobro("PAGO", "10.00", "deposito 80-" + reverso));
        String id = acto.path("id").asText();
        assertThat(rechazaLaBase(
                        "UPDATE nucleo_financiero.acto_de_restitucion SET monto = 1 WHERE id = '%s'".formatted(id)))
                .contains("R-BIL-62");
        assertThat(rechazaLaBase("DELETE FROM nucleo_financiero.acto_de_restitucion WHERE id = '%s'".formatted(id)))
                .contains("R-BIL-62");
        assertThat(rechazaLaBase(alta("PAGO", "95.00", pide, "SOLICITADO"))).contains("R-BIL-63");
        assertThat(rechazaLaBase(alta("PAGO", "5.00", autorizoElReverso, "SOLICITADO")))
                .contains("R-BIL-62");
        assertThat(rechazaLaBase(alta("PAGO", "5.00", persona, "SOLICITADO"))).contains("R-BIL-62");
        assertThat(rechazaLaBase(alta("PAGO", "5.00", pide, "AUTORIZADO"))).contains("R-BIL-62");
    }

    private String alta(String tipo, String monto, UUID quien, String estado) {
        return """
               INSERT INTO nucleo_financiero.acto_de_restitucion
                   (reverso_transaccion_id, tipo, monto, moneda, motivo, comprobante, recibido_en, clave_idempotencia, estado,
                    solicitado_por, solicitado_en)
               VALUES ('%s', '%s', %s, 'BOB', 'Prueba directa contra la base', 'directa', CURRENT_DATE, '%s', '%s', '%s', now())"""
                .formatted(reverso, tipo, monto, UUID.randomUUID(), estado, quien);
    }
}
