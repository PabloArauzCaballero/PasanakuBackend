package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;

/** CU-14 · lo que ve Contabilidad de los reversos pedidos, por HTTP y con el rol real de la base. */
class CU14SolicitudesDeReversoTest extends BaseDelLibro {

    private static final String MOTIVO = "El proveedor cobro dos veces la misma orden";

    @BeforeEach
    @AfterEach
    void sinSolicitudes() {
        sinDisparadores("DELETE FROM nucleo_financiero.solicitud_reverso WHERE clave_idempotencia LIKE 'lista-%'");
        sinDisparadores("DELETE FROM nucleo_financiero.reverso_transaccion WHERE motivo LIKE '%(lista)'");
    }

    private UUID recarga(String monto) {
        return movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), monto, "BOB", null);
    }

    private UUID reverso(UUID original, UUID espejo, UUID autoriza, int minuto) {
        UUID id = UUID.randomUUID();
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.reverso_transaccion
                    (id, transaccion_original_id, transaccion_reverso_id, autorizada_por, tipo, motivo, monto_reversado, estado,
                     solicitada_en, ejecutada_en)
                VALUES (?, ?, ?::uuid, ?, 'ERROR_OPERATIVO', ?, 10, 'EJECUTADO', ?::timestamptz, now())""",
                id,
                original,
                espejo,
                autoriza,
                MOTIVO + " (lista)",
                hora(minuto));
        return id;
    }

    /** {@code autoriza} o {@code rechaza}, segun el estado; en CADUCADA y SOLICITADA no hay nadie. */
    private UUID solicitud(UUID original, String estado, UUID pide, UUID resuelve, UUID reverso, int minuto) {
        UUID id = UUID.randomUUID();
        boolean rechazada = "RECHAZADA".equals(estado);
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.solicitud_reverso
                    (id, transaccion_original_id, solicitada_por, autorizada_por, rechazada_por, reverso_transaccion_id,
                     clave_idempotencia, tipo, motivo, estado, motivo_rechazo, solicitada_en, resuelta_en)
                VALUES (?, ?, ?, ?::uuid, ?::uuid, ?::uuid, ?, 'ERROR_OPERATIVO', ?, ?, ?, ?::timestamptz,
                        CASE WHEN ? = 'SOLICITADA' THEN NULL ELSE now() END)""",
                id,
                original,
                pide,
                rechazada ? null : resuelve,
                rechazada ? resuelve : null,
                reverso,
                "lista-" + id,
                MOTIVO,
                estado,
                rechazada || "CADUCADA".equals(estado) ? "Estaba bien cobrado: no corresponde." : null,
                hora(minuto),
                estado);
        return id;
    }

    /** Mas nuevas que cualquier otra de la suite: el listado va de la mas nueva a la mas vieja. */
    private static String hora(int minuto) {
        return "2031-01-01T10:%02d:00Z".formatted(minuto);
    }

    private Http listado(String filtros) {
        var pedido = get("/billetera/reversos");
        UriComponentsBuilder.fromUriString(filtros)
                .build()
                .getQueryParams()
                .forEach((n, v) -> pedido.param(n, v.get(0)));
        return pedirComo(operador, "BACKOFFICE", pedido, "CONTABILIDAD_LIBRO_LEER");
    }

    private static List<String> ids(JsonNode pagina) {
        var salida = new ArrayList<String>();
        pagina.path("items").forEach(i -> salida.add(i.path("id").asText()));
        return salida;
    }

    @Test
    @DisplayName("cuadre · cada reverso pedido sale con su estado, quien lo pidio, quien lo resolvio y en que quedo")
    void cadaEstado() {
        UUID pide = fixtura.usuario();
        UUID resuelve = fixtura.usuario();
        UUID cuota = UUID.randomUUID();
        UUID hecha = movimiento("APORTE_A_GRUPO", "OBLIGACION_APORTE", cuota, "80.00", "BOB", null);
        UUID espejo = movimiento("REVERSO", "AJUSTE", hecha, "80.00", "BOB", null);
        UUID sinSaldo = recarga("30.00");
        UUID vieja = recarga("40.00");
        String pendiente =
                solicitud(recarga("10.00"), "SOLICITADA", pide, null, null, 1).toString();
        String rechazada = solicitud(recarga("20.00"), "RECHAZADA", pide, resuelve, null, 2)
                .toString();
        String ejecutada = solicitud(hecha, "EJECUTADA", pide, resuelve, reverso(hecha, espejo, resuelve, 3), 3)
                .toString();
        String conDeuda = solicitud(sinSaldo, "EJECUTADA", pide, resuelve, reverso(sinSaldo, null, resuelve, 4), 4)
                .toString();
        String caduca =
                solicitud(recarga("50.00"), "CADUCADA", pide, null, null, 5).toString();
        String antigua = reverso(vieja, null, resuelve, 6).toString();

        var r = listado("?limite=6");

        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        var items = r.json().path("items");
        // Un reverso con solicitud sale una sola vez, por su solicitud.
        assertThat(ids(r.json())).containsExactly(antigua, caduca, conDeuda, ejecutada, rechazada, pendiente);

        assertThat(items.get(0).path("estado").asText()).isEqualTo("EJECUTADA");
        assertThat(items.get(0).hasNonNull("solicitadaPor"))
                .as("no quedo registrado")
                .isFalse();
        assertThat(items.get(0).path("resueltaPor").asText()).isEqualTo(resuelve.toString());
        assertThat(items.get(1).hasNonNull("resueltaPor")).as("caduco sola").isFalse();
        assertThat(items.get(2).path("restitucionPendiente").asBoolean()).isTrue();
        assertThat(items.get(2).hasNonNull("transaccionReversoId")).isFalse();
        var ok = items.get(3);
        assertThat(ok.path("restitucionPendiente").asBoolean()).isFalse();
        assertThat(ok.path("transaccionReversoId").asText()).isEqualTo(espejo.toString());
        assertThat(ok.path("obligacionId").asText()).isEqualTo(cuota.toString());
        assertThat(ok.path("importe").path("monto").asText()).isEqualTo("80.00");
        assertThat(ok.path("importe").path("moneda").asText()).isEqualTo("BOB");
        assertThat(ok.path("solicitadaPor").asText()).isEqualTo(pide.toString());
        assertThat(items.get(4).path("resueltaPor").asText()).isEqualTo(resuelve.toString());
        assertThat(items.get(4).path("motivoRechazo").asText()).contains("no corresponde");
        assertThat(items.get(5).hasNonNull("resueltaEn")).isFalse();
        assertThat(items.get(5).hasNonNull("obligacionId")).isFalse();
        assertThat(rastros(persona, "LECTURA")).isEqualTo(1);
    }

    @Test
    @DisplayName("rls · las paginas de a dos traen todo sin repetir, y el estado se filtra en la base")
    void paginas() {
        UUID pide = fixtura.usuario();
        var esperadas = new ArrayList<String>();
        for (int i = 5; i > 0; i--) {
            // Las cinco a la misma hora: desempata el identificador.
            esperadas.add(solicitud(recarga("10.00"), i % 2 == 0 ? "CADUCADA" : "SOLICITADA", pide, null, null, 7)
                    .toString());
        }

        var vistas = new ArrayList<String>();
        String cursor = "";
        for (int i = 0; i < 3; i++) {
            var p = listado("?limite=2" + cursor).json();
            vistas.addAll(ids(p));
            cursor = "&antesDe=" + p.path("proximoAntesDe").asText() + "&antesDeId="
                    + p.path("proximoAntesDeId").asText();
        }

        assertThat(vistas.subList(0, 5)).containsExactlyInAnyOrderElementsOf(esperadas);
        assertThat(vistas).doesNotHaveDuplicates();
        assertThat(ids(listado("?estado=CADUCADA&limite=2").json()))
                .allMatch(esperadas::contains)
                .hasSize(2);
    }

    @Test
    @DisplayName(
            "rechaza · sin el permiso del libro es 403 y sin rastro; un cursor a medias 422; un estado inventado 400")
    void rechazos() {
        solicitud(recarga("10.00"), "SOLICITADA", fixtura.usuario(), null, null, 8);
        var ruta = "/billetera/reversos";

        assertThat(pedirComo(operador, "BACKOFFICE", get(ruta), "AUDITORIA_LEER", "REVERSO_SOLICITAR")
                        .estado())
                .isEqualTo(403);
        assertThat(pedirComo(persona, "PARTICIPANTE", get(ruta), "BILLETERA_VER")
                        .estado())
                .isEqualTo(403);
        assertThat(rastros(persona, "LECTURA")).isZero();
        var medio = listado("?antesDeId=" + UUID.randomUUID());
        assertThat(medio.estado()).isEqualTo(422);
        assertThat(medio.codigo()).isEqualTo("AP-CU14-04");
        assertThat(listado("?estado=INVENTADO").estado()).isEqualTo(400);
    }

    @Test
    @DisplayName("rechaza · una pendiente que hoy no se puede autorizar dice por que")
    void cuotaConQr() {
        UUID cuota = movimientoDe(
                fixtura.puenteDeCustodia(),
                "APORTE_A_GRUPO",
                "OBLIGACION_APORTE",
                UUID.randomUUID(),
                "60.00",
                "BOB",
                null);
        sinDisparadores(
                "UPDATE nucleo_financiero.movimiento_billetera SET sentido = 'DEBITO' WHERE transaccion_id = ?", cuota);
        solicitud(cuota, "SOLICITADA", fixtura.usuario(), null, null, 9);

        assertThat(listado("?limite=1")
                        .json()
                        .path("items")
                        .get(0)
                        .path("impedimento")
                        .asText())
                .isEqualTo("CUOTA_CON_QR");
    }
}
