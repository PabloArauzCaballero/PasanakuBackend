package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Condicion 132 · que pagos no se reversan a mano, por HTTP y con el rol REAL del servicio. {@code publicidad} y {@code tarifas}
 * son dobles declarados (regla 65); la compra se retiene y se paga con los mismos casos de uso que usa la entrega confirmada.
 */
class CU14ReversaDirectaTest extends BaseDeNegocioPorQr {

    private static final String MOTIVO = "Se cobro dos veces la misma venta en el mostrador del local.";

    @Autowired
    private CU13RetenerSaldo retenciones;

    @Autowired
    private CU12TransferirSaldo transferencias;

    private Http operador(MockHttpServletRequestBuilder operacion, String cuerpo, String permiso) {
        UUID quien = fixtura.usuario();
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + quien, 404, "{\"codigo\":\"AP-VAL-05\"}");
        return como(quien, operacion, cuerpo, permiso);
    }

    private Http como(UUID quien, MockHttpServletRequestBuilder operacion, String cuerpo, String permiso) {
        try {
            var r = mvc.perform(operacion
                            .contentType("application/json")
                            .content(cuerpo)
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .with(Sesiones.enSesion(quien, UUID.randomUUID(), "BACKOFFICE", permiso)))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Http pide(UUID transaccion) {
        return operador(
                post("/billetera/reversos"),
                "{\"transaccionOriginalId\":\"%s\",\"tipo\":\"ERROR_OPERATIVO\",\"motivo\":\"%s\"}"
                        .formatted(transaccion, MOTIVO),
                "REVERSO_SOLICITAR");
    }

    private Http autoriza(UUID solicitud) {
        return operador(post("/billetera/reversos/{id}/autorizacion", solicitud), "", "REVERSO_AUTORIZAR");
    }

    /** Una solicitud pedida antes de esta regla, todavia pendiente. */
    private UUID deAntes(UUID pago) {
        UUID solicitud = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.solicitud_reverso
                    (id, transaccion_original_id, solicitada_por, clave_idempotencia, tipo, motivo, estado)
                VALUES (?, ?, ?, ?, 'ERROR_OPERATIVO', ?, 'SOLICITADA')""",
                solicitud,
                pago,
                fixtura.usuario(),
                "de-antes-" + solicitud,
                MOTIVO);
        return solicitud;
    }

    private String estadoDe(UUID solicitud) {
        return dslFixtura
                .fetchValue("SELECT estado FROM nucleo_financiero.solicitud_reverso WHERE id = ?", solicitud)
                .toString();
    }

    private int reversosDe(UUID transaccion) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id = ?",
                transaccion);
    }

    /** Ni se pide ni se autoriza la que ya estaba pedida; esa se puede rechazar y no queda trabada. */
    private void noSeReversa(UUID pago, String codigo, String saldosDeQuienPago) {
        var pedido = pide(pago);
        assertThat(pedido.estado()).as(pedido.crudo()).isEqualTo(422);
        assertThat(pedido.codigo()).isEqualTo(codigo);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.solicitud_reverso WHERE transaccion_original_id = ?",
                        pago))
                .isZero();

        UUID pendiente = deAntes(pago);
        var firmado = autoriza(pendiente);
        assertThat(firmado.estado()).as(firmado.crudo()).isEqualTo(422);
        assertThat(firmado.codigo()).isEqualTo(codigo);
        assertThat(estadoDe(pendiente)).isEqualTo("SOLICITADA");
        assertThat(reversosDe(pago)).isZero();
        assertThat(saldos(billetera)).isEqualTo(saldosDeQuienPago);

        var rechazo = operador(
                post("/billetera/reversos/{id}/rechazo", pendiente),
                "{\"motivo\":\"El caso queda registrado en soporte.\"}",
                "REVERSO_AUTORIZAR");
        assertThat(rechazo.estado()).as(rechazo.crudo()).isEqualTo(200);
        assertThat(estadoDe(pendiente)).isEqualTo("RECHAZADA");
    }

    private UUID compraEntregada() {
        UUID compra = UUID.randomUUID();
        UUID retencion = retenciones
                .retener(
                        new EntradaRetencion(
                                billetera,
                                EscenarioDeRetiro.bob("60.00"),
                                "COMPRA_A_ALIADO",
                                Optional.empty(),
                                Optional.of("COMPRA_A_ALIADO"),
                                Optional.of(compra),
                                Optional.of(OffsetDateTime.now(ZoneOffset.UTC).plusDays(7))),
                        "ret-" + compra,
                        contextoDe(persona))
                .retencionId();
        // Como lo pide publicidad al confirmarse la entrega: por su ruta, con el rol del servicio.
        var pagado = como(
                fixtura.usuario(),
                post("/billetera/retenciones/{id}/pago-a-aliado", retencion),
                "",
                "SERVICIO_PUBLICIDAD");
        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(200);
        return UUID.fromString(pagado.json().path("transaccionId").asText());
    }

    private UUID billeteraDeOtra() {
        return fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
    }

    private UUID pagoConQr(String contenido, String monto) {
        var pagado = pagar(persona, billetera, contenido, monto, UUID.randomUUID());
        assertThat(pagado.crudo()).contains("transaccionId");
        return UUID.fromString(pagado.json().path("transaccionId").asText());
    }

    private String qrDePersona(String modalidad) {
        UUID cobra = fixtura.usuario();
        UUID suya = fixtura.billetera(cobra, "ESTANDAR", BigDecimal.ZERO);
        String importe = "DINAMICO".equals(modalidad) ? ",\"monto\":{\"monto\":\"30.00\",\"moneda\":\"BOB\"}" : "";
        var r = enviar(
                cobra,
                "/billetera/qr",
                null,
                "{\"cuentaBilleteraId\":\"" + suya + "\",\"modalidad\":\"" + modalidad + "\"" + importe + "}");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("contenido").asText();
    }

    @Test
    @DisplayName(
            "Dada una compra ya entregada y pagada al aliado · Cuando alguien pide o autoriza a mano su reversa · Entonces se rechaza con AP-CU14-11 y no se mueve saldo")
    void compraYaEntregada() {
        UUID pago = compraEntregada();
        assertThat(saldos(billetera)).isEqualTo("940.00/0.00");

        assertThat(pide(pago).crudo()).contains("registra el caso en Soporte");
        noSeReversa(pago, "AP-CU14-11", "940.00/0.00");
    }

    @Test
    @DisplayName(
            "Dado un pago con QR · Cuando alguien pide o autoriza a mano su reversa · Entonces se rechaza con AP-CU14-12 y no se mueve saldo")
    void pagoAlNegocio() {
        noSeReversa(pagoConQr(qr("30.00"), "30.00"), "AP-CU14-12", "970.00/0.00");
    }

    @Test
    @DisplayName("rechaza · el QR sin importe de un negocio tampoco se reversa a mano (AP-CU14-12)")
    void pagoAlNegocioSinImporte() {
        noSeReversa(pagoConQr(qr(null), "30.00"), "AP-CU14-12", "970.00/0.00");
    }

    @Test
    @DisplayName("rechaza · el QR entre personas, con importe o sin el, tampoco se reversa a mano (AP-CU14-12)")
    void pagoEntrePersonas() {
        noSeReversa(pagoConQr(qrDePersona("DINAMICO"), "30.00"), "AP-CU14-12", "970.00/0.00");
        noSeReversa(pagoConQr(qrDePersona("ESTATICO"), "30.00"), "AP-CU14-12", "940.00/0.00");
    }

    @Test
    @DisplayName(
            "cuadre · la transferencia comun se sigue reversando: se pide, otra persona la autoriza y el saldo vuelve")
    void laTransferenciaSi() {
        UUID transferida = transferencias
                .ejecutar(
                        new EntradaTransferencia(
                                UUID.randomUUID().toString(),
                                billetera,
                                billeteraDeOtra(),
                                EscenarioDeRetiro.bob("30.00"),
                                "Transferencia comun",
                                Optional.empty(),
                                Optional.empty()),
                        contextoDe(persona))
                .transaccionId();

        var pedido = pide(transferida);
        assertThat(pedido.estado()).as(pedido.crudo()).isEqualTo(201);
        var firmado = autoriza(UUID.fromString(pedido.json().path("solicitudId").asText()));

        assertThat(firmado.estado()).as(firmado.crudo()).isEqualTo(201);
        assertThat(reversosDe(transferida)).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }
}
