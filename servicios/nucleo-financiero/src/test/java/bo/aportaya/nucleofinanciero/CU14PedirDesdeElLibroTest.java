package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.plataforma.pruebas.web.Sesiones;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CU-14 · pedir un reverso desde la operacion del libro, con el permiso que pide y no autoriza y el rol real de la base. */
class CU14PedirDesdeElLibroTest extends BaseDelLibro {

    private static final String PIDE = "REVERSO_SOLICITAR";
    private static final String AUTORIZA = "REVERSO_AUTORIZAR";

    @AfterEach
    void sinSolicitudes() {
        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.solicitud_reverso s USING nucleo_financiero.transaccion_billetera t
                 WHERE t.id = s.transaccion_original_id AND t.clave_idempotencia LIKE 'libro-%'""");
    }

    private UUID orden = UUID.randomUUID();

    private JsonNode reverso(String clase, UUID id) {
        return libro("operaciones/" + clase + "/" + id).json().path("reverso");
    }

    private MockHttpServletResponse como(
            UUID quien, MockHttpServletRequestBuilder pedido, String cuerpo, String... permisos) throws Exception {
        return mvc.perform(pedido.contentType("application/json")
                        .content(cuerpo)
                        .with(Sesiones.enSesion(quien, UUID.randomUUID(), "BACKOFFICE", permisos)))
                .andReturn()
                .getResponse();
    }

    private MockHttpServletResponse pedir(UUID quien, UUID transaccion, UUID clave, String... permisos)
            throws Exception {
        return como(
                quien,
                post("/billetera/reversos").header("Idempotency-Key", clave.toString()),
                """
                {"transaccionOriginalId":"%s","tipo":"ERROR_OPERATIVO","motivo":"El proveedor cobro dos veces la misma orden"}"""
                        .formatted(transaccion),
                permisos);
    }

    private int solicitudes(UUID transaccion) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.solicitud_reverso WHERE transaccion_original_id = ?",
                transaccion);
    }

    @Test
    @DisplayName(
            "reintento · se pide desde la operacion una sola vez y no mueve plata; despues la operacion dice que ya esta pedido")
    void sePideUnaVez() throws Exception {
        UUID recarga = movimiento("RECARGA", "ORDEN_RECARGA", orden, "25.00", "BOB", null);
        assertThat(reverso("RECARGA", orden).path("transaccionOriginalId").asText())
                .isEqualTo(recarga.toString());
        assertThat(reverso("RECARGA", orden).hasNonNull("impedimento")).isFalse();
        String antes = saldos(billetera);
        UUID clave = UUID.randomUUID();

        var primera = pedir(operador, recarga, clave, PIDE);
        var segunda = pedir(operador, recarga, clave, PIDE);

        assertThat(primera.getStatus()).as(primera.getContentAsString()).isEqualTo(201);
        assertThat(segunda.getContentAsString()).isEqualTo(primera.getContentAsString());
        assertThat(solicitudes(recarga)).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo(antes);
        assertThat(reverso("RECARGA", orden).path("impedimento").asText()).isEqualTo("YA_PEDIDO");
    }

    @Test
    @DisplayName(
            "rechaza · quien solo pide no autoriza ni rechaza lo ajeno (403), y acumular los dos permisos no lo deja firmar lo suyo")
    void pedirNoEsAutorizar() throws Exception {
        UUID recarga = movimiento("RECARGA", "ORDEN_RECARGA", orden, "25.00", "BOB", null);
        assertThat(pedir(operador, recarga, UUID.randomUUID(), "CONTABILIDAD_LIBRO_LEER", "AUDITORIA_LEER")
                        .getStatus())
                .isEqualTo(403);
        assertThat(solicitudes(recarga)).isZero();
        var pedida = pedir(operador, recarga, UUID.randomUUID(), PIDE);
        String solicitud =
                JSON.readTree(pedida.getContentAsString()).path("solicitudId").asText();
        UUID otra = fixtura.usuario();

        var firma = post("/billetera/reversos/{solicitudId}/autorizacion", solicitud);
        assertThat(como(otra, firma, "", PIDE).getStatus()).isEqualTo(403);
        assertThat(como(
                                otra,
                                post("/billetera/reversos/{solicitudId}/rechazo", solicitud),
                                "{\"motivo\":\"No corresponde: estaba bien cobrado.\"}",
                                PIDE)
                        .getStatus())
                .isEqualTo(403);
        var propia =
                como(operador, post("/billetera/reversos/{solicitudId}/autorizacion", solicitud), "", PIDE, AUTORIZA);
        assertThat(propia.getStatus()).isEqualTo(422);
        assertThat(propia.getContentAsString()).contains("AP-CU14-02");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id = ?",
                        recarga))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · lo ya reversado, la cuota con QR y lo que ya es una devolucion no se ofrecen, y dicen por que")
    void loQueNoSeOfrece() {
        UUID recarga = movimiento("RECARGA", "ORDEN_RECARGA", orden, "25.00", "BOB", null);
        sinDisparadores(
                "UPDATE nucleo_financiero.transaccion_billetera SET estado = 'REVERSADA' WHERE id = ?", recarga);
        movimiento("REVERSO", "AJUSTE", recarga, "25.00", "BOB", null);
        assertThat(reverso("RECARGA", orden).path("impedimento").asText()).isEqualTo("YA_DEVUELTA");

        UUID cuota = UUID.randomUUID();
        UUID conQr = movimientoDe(
                fixtura.puenteDeCustodia(), "APORTE_A_GRUPO", "OBLIGACION_APORTE", cuota, "60.00", "BOB", null);
        sinDisparadores(
                "UPDATE nucleo_financiero.movimiento_billetera SET sentido = 'DEBITO' WHERE transaccion_id = ?", conQr);
        assertThat(reverso("APORTE", cuota).path("impedimento").asText()).isEqualTo("CUOTA_CON_QR");

        UUID reembolso = UUID.randomUUID();
        movimiento("DEVOLUCION", "OBLIGACION_APORTE", reembolso, "60.00", "BOB", null);
        assertThat(reverso("REEMBOLSO", reembolso).isObject()).isFalse();
        assertThat(reverso("RECARGA", UUID.randomUUID()).isObject())
                .as("sin movimiento")
                .isFalse();
    }
}
