package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-10 / CU-11 · un operador hace de proveedor de prueba con recargas y retiros de otras personas. El servicio entero por
 * HTTP, con el rol real de la base y los mismos dobles que se despliegan en TEST.
 */
class CU11SimulacionDeOperacionTest extends BaseDeSimulacionDeOperacion {

    @Test
    @DisplayName("cuadre · la recarga de otra persona se acredita una sola vez, y su asiento cuadra")
    void recarga() {
        UUID orden = recargaPedida("150.00");
        var pagina = recargas(RECARGAS);
        assertThat(ordenes(pagina)).containsExactly(orden.toString());
        assertThat(pagina.json()
                        .path("items")
                        .get(0)
                        .path("monto")
                        .path("monto")
                        .asText())
                .isEqualTo("150.00");
        assertThat(pagina.crudo()).doesNotContain(persona.toString(), billetera.toString());

        for (int i = 0; i < 2; i++) {
            var r = acreditar(operador, orden, RECARGAS);
            assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
            assertThat(r.json().path("estado").asText()).isEqualTo("ACREDITADA");
        }

        assertThat(saldos(billetera)).isEqualTo("1150.00/0.00");
        assertThat(asientoDe(transaccionDe("orden_recarga", orden)))
                .hasSize(2)
                .anyMatch(l -> l.contains("debe=150.00 haber=0.00"))
                .anyMatch(l -> l.contains("debe=0.00 haber=150.00"));
        assertThat(ordenes(recargas(RECARGAS))).isEmpty();
    }

    @Test
    @DisplayName("cuadre · un retiro pagado sale una vez y uno rechazado vuelve entero; ninguno cambia de final")
    void retiros() {
        UUID pagado = retiroPedido("100.00");
        UUID rechazado = retiroPedido("30.00");
        assertThat(saldos(billetera)).isEqualTo("870.00/130.00");
        assertThat(ordenes(retiros(RETIROS))).containsExactlyInAnyOrder(pagado.toString(), rechazado.toString());

        assertThat(terminar(operador, pagado, "PAGADO", RETIROS)
                        .json()
                        .path("estado")
                        .asText())
                .isEqualTo("PAGADA");
        assertThat(terminar(operador, pagado, "PAGADO", RETIROS).estado()).isEqualTo(200);
        assertThat(terminar(operador, rechazado, "RECHAZADO", RETIROS)
                        .json()
                        .path("estado")
                        .asText())
                .isEqualTo("RECHAZADA");

        assertThat(terminar(operador, pagado, "RECHAZADO", RETIROS).codigo()).isEqualTo("AP-CU11-19");
        assertThat(terminar(operador, rechazado, "PAGADO", RETIROS).codigo()).isEqualTo("AP-CU11-19");
        assertThat(saldos(billetera)).isEqualTo("900.00/0.00");
        assertThat(asientoDe(transaccionDe("orden_retiro", pagado)))
                .anyMatch(l -> l.contains("debe=100.00"))
                .anyMatch(l -> l.contains("haber=100.00"));
        assertThat(ordenes(retiros(RETIROS))).isEmpty();
    }

    @Test
    @DisplayName("rechaza · la recarga que el proveedor de prueba rechaza queda cerrada: ni saldo, ni asiento, ni cobro despues")
    void recargaRechazada() {
        UUID orden = recargaPedida("150.00");
        String antes = saldos(billetera);
        for (int i = 0; i < 2; i++) {
            var r = rechazarRecarga(operador, orden, RECARGAS);
            assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
            assertThat(r.json().path("estado").asText()).isEqualTo("RECHAZADA");
        }

        assertThat(estadoDeLaRecarga(orden)).isEqualTo("RECHAZADA");
        assertThat(acreditar(operador, orden, RECARGAS).estado()).isEqualTo(422);
        assertThat(saldos(billetera)).isEqualTo(antes);
        assertThat(transaccionDe("orden_recarga", orden)).isNull();
        assertThat(ordenes(recargas(RECARGAS))).isEmpty();
    }

    @Test
    @DisplayName("rechaza · una recarga ya acreditada no se puede rechazar, ni la propia")
    void acreditadaNoSeRechaza() {
        UUID acreditada = recargaPedida("150.00");
        assertThat(acreditar(operador, acreditada, RECARGAS).estado()).isEqualTo(200);
        assertThat(rechazarRecarga(operador, acreditada, RECARGAS).estado()).isEqualTo(422);
        assertThat(estadoDeLaRecarga(acreditada)).isEqualTo("ACREDITADA");
        assertThat(saldos(billetera)).isEqualTo("1150.00/0.00");
        UUID propia = recargaPedida("20.00");
        assertThat(rechazarRecarga(persona, propia, RECARGAS).codigo()).isEqualTo("AP-CU10-11");
        assertThat(estadoDeLaRecarga(propia)).isEqualTo("PENDIENTE");
    }

    @Test
    @DisplayName("rechaza · nadie simula lo propio como operador, aunque tenga el permiso, y no se mueve nada")
    void loPropio() {
        UUID recarga = recargaPedida("150.00");
        UUID retiro = retiroPedido("100.00");

        assertThat(acreditar(persona, recarga, RECARGAS).codigo()).isEqualTo("AP-CU10-11");
        assertThat(terminar(persona, retiro, "PAGADO", RETIROS).codigo()).isEqualTo("AP-CU11-27");
        assertThat(terminar(persona, retiro, "RECHAZADO", RETIROS).codigo()).isEqualTo("AP-CU11-27");

        assertThat(bitacora(recarga)).isEmpty();
        assertThat(bitacora(retiro)).isEmpty();
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
        assertThat(ordenes(recargas(RECARGAS))).containsExactly(recarga.toString());
        assertThat(ordenes(retiros(RETIROS))).containsExactly(retiro.toString());
    }

    @Test
    @DisplayName(
            "rechaza · quien trabaja en el negocio no contesta su retiro, aunque lo pidio otra persona; sin saberlo, tampoco")
    void elRetiroDelNegocio() {
        UUID negocio = UUID.randomUUID();
        UUID retiro = retiroPedido("100.00");
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'SOCIO_COMERCIAL', usuario_id = NULL, socio_comercial_id = ? WHERE id = ?",
                negocio,
                billetera);
        String ruta = "/socios/interno/" + negocio + "/representantes/" + operador;
        try {
            otros.contesta(
                    ruta,
                    200,
                    "{\"socioId\":\"%s\",\"usuarioId\":\"%s\",\"rol\":\"ATENCION\",\"estadoSocio\":\"ACTIVO\"}"
                            .formatted(negocio, operador));
            assertThat(terminar(operador, retiro, "PAGADO", RETIROS).codigo()).isEqualTo("AP-CU11-27");
            otros.contesta(ruta, 500, "{}");
            assertThat(terminar(operador, retiro, "PAGADO", RETIROS).codigo()).isEqualTo("AP-CU11-28");
            assertThat(bitacora(retiro)).isEmpty();
            assertThat(estadoDe(retiro)).isEqualTo("AUTORIZADA");

            otros.contesta(ruta, 404, "{\"codigo\":\"AP-VAL-05\"}");
            otros.contesta(
                    "/socios/interno/" + negocio + "/freno",
                    200,
                    "{\"socioId\":\"%s\",\"frenado\":false,\"version\":1}".formatted(negocio));
            // Lo acumulado de un negocio no sale por ningun camino sin las dos firmas de Tesoreria, tampoco por este
            // (condicion 133).
            assertThat(terminar(operador, retiro, "RECHAZADO", RETIROS).codigo())
                    .isEqualTo("AP-CU11-23");
            assertThat(estadoDe(retiro)).isEqualTo("AUTORIZADA");
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.orden_retiro SET liberacion_propuesta_por = ?, liberacion_propuesta_en = now(), liberada_por = ?, liberada_en = now() WHERE id = ?",
                    fixtura.usuario(),
                    fixtura.usuario(),
                    retiro);
            var ajeno = terminar(operador, retiro, "RECHAZADO", RETIROS);
            assertThat(ajeno.estado()).as(ajeno.crudo()).isEqualTo(200);
            assertThat(estadoDe(retiro)).isEqualTo("RECHAZADA");
        } finally {
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET tipo = 'USUARIO', usuario_id = ?, socio_comercial_id = NULL WHERE id = ?",
                    persona,
                    billetera);
        }
    }

    @Test
    @DisplayName(
            "rechaza · un retiro sin autorizar no se contesta, y esa respuesta no queda guardada para cuando se autorice")
    void sinAutorizar() {
        UUID retiro = retiroPedido("100.00");
        dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = 'PENDIENTE' WHERE id = ?", retiro);
        assertThat(terminar(operador, retiro, "PAGADO", RETIROS).codigo()).isEqualTo("AP-CU11-19");
        assertThat(estadoDe(retiro)).isEqualTo("PENDIENTE");

        dslFixtura.execute("UPDATE nucleo_financiero.orden_retiro SET estado = 'AUTORIZADA' WHERE id = ?", retiro);
        var r = terminar(operador, retiro, "RECHAZADO", RETIROS);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(estadoDe(retiro)).isEqualTo("RECHAZADA");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("rechaza · cada permiso abre solo lo suyo; una orden que no existe es 404 y medio cursor no pasa")
    void permisos() {
        UUID recarga = recargaPedida("150.00");
        UUID retiro = retiroPedido("100.00");

        assertThat(recargas(RETIROS).estado()).isEqualTo(403);
        assertThat(retiros(RECARGAS).estado()).isEqualTo(403);
        assertThat(acreditar(operador, recarga, RETIROS, "RECARGA_VER", "BILLETERA_OPERAR")
                        .estado())
                .isEqualTo(403);
        assertThat(terminar(operador, retiro, "PAGADO", RECARGAS, "AUDITORIA_LEER", "BILLETERA_OPERAR")
                        .estado())
                .isEqualTo(403);
        assertThat(acreditar(operador, UUID.randomUUID(), RECARGAS).codigo()).isEqualTo("AP-CU10-09");
        assertThat(terminar(operador, UUID.randomUUID(), "PAGADO", RETIROS).codigo())
                .isEqualTo("AP-CU11-16");
        assertThat(recargas(RECARGAS, "despuesDeId", recarga.toString()).codigo())
                .isEqualTo("AP-CU10-10");
        assertThat(retiros(RETIROS, "despuesDeId", retiro.toString()).codigo()).isEqualTo("AP-CU11-20");
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    @Test
    @DisplayName("cuadre · leer y simular lo ajeno deja rastro de quien fue, de quien era y que contesto")
    void rastro() {
        UUID recarga = recargaPedida("150.00");
        recargas(RECARGAS);
        assertThat(rastros(operador, persona)).isEqualTo(1);
        acreditar(operador, recarga, RECARGAS);
        assertThat(rastros(operador, persona)).isEqualTo(2);

        UUID retiro = retiroPedido("100.00");
        retiros(RETIROS);
        terminar(operador, retiro, "PAGADO", RETIROS);
        assertThat(rastros(operador, persona)).isEqualTo(4);
        assertThat(bitacora(recarga)).containsExactly(operador + " PAGADA true");
        assertThat(bitacora(retiro)).containsExactly(operador + " PAGADA true");
    }

    @Test
    @DisplayName(
            "cuadre · de la mas nueva a la mas antigua y de a paginas; la vencida, la de banco y la que se enfria no estan")
    void paginas() {
        UUID vieja = recargaPedida("10.00");
        UUID nueva = recargaPedida("20.00");
        UUID vencida = recargaPedida("30.00");
        UUID deBanco = recargaPedida("40.00");
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET solicitada_en = now() - interval '1 minute' WHERE id = ?",
                vieja);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET expira_en = now() - interval '1 minute' WHERE id = ?",
                vencida);
        dslFixtura.execute("UPDATE nucleo_financiero.orden_recarga SET qr_origen = 'BANCO' WHERE id = ?", deBanco);

        var primera = recargas(RECARGAS, "limite", "1");
        assertThat(ordenes(primera)).containsExactly(nueva.toString());
        var segunda = recargas(
                RECARGAS,
                "limite",
                "1",
                "despuesDeFecha",
                primera.json().path("proximoFecha").asText(),
                "despuesDeId",
                primera.json().path("proximoId").asText());
        assertThat(ordenes(segunda)).containsExactly(vieja.toString());
        assertThat(segunda.json().path("proximoId").asText("null")).isEqualTo("null");

        UUID enfriandose = retiroPedido("100.00");
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET ventana_enfriamiento_hasta = now() + interval '1 day' WHERE id = ?",
                enfriandose);
        assertThat(ordenes(retiros(RETIROS))).isEmpty();
        assertThat(terminar(operador, enfriandose, "PAGADO", RETIROS).codigo()).isEqualTo("AP-CU11-03");
        assertThat(acreditar(operador, deBanco, RECARGAS).codigo()).isEqualTo("AP-CU10-05");
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    @Test
    @DisplayName("concurrencia · dos operadores a la vez: la recarga entra una vez y el retiro tiene un solo final")
    void aLaVez() throws Exception {
        UUID otro = fixtura.usuario();
        UUID recarga = recargaPedida("150.00");
        var pagos = juntos(() -> acreditar(operador, recarga, RECARGAS), () -> acreditar(otro, recarga, RECARGAS));
        assertThat(pagos).anyMatch(r -> r.estado() == 200).noneMatch(r -> r.estado() >= 500);
        assertThat(saldos(billetera)).isEqualTo("1150.00/0.00");

        UUID retiro = retiroPedido("100.00");
        var finales = juntos(
                () -> terminar(operador, retiro, "PAGADO", RETIROS),
                () -> terminar(otro, retiro, "RECHAZADO", RETIROS));
        assertThat(finales).noneMatch(r -> r.estado() >= 500);
        assertThat(finales.stream().filter(r -> r.estado() == 200)).hasSizeLessThanOrEqualTo(1);
        String estado = dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.orden_retiro WHERE id = ?", retiro)
                .get(0, String.class);
        assertThat(estado).isIn("PAGADA", "RECHAZADA");
        assertThat(saldos(billetera)).isEqualTo("PAGADA".equals(estado) ? "1050.00/0.00" : "1150.00/0.00");
    }

    @Test
    @DisplayName("cuadre · en prueba, el menu sabe que se pueden simular las dos; a una persona no le contesta")
    void loSimulable() {
        for (String permiso : List.of("RECARGA_VER", RECARGAS, RETIROS)) {
            var r = pedirComo(operador, "TESORERIA", get("/billetera/simulaciones"), permiso);
            assertThat(r.crudo()).contains("\"recargas\":true").contains("\"retiros\":true");
        }
        assertThat(pedir(persona, get("/billetera/simulaciones")).estado()).isEqualTo(403);
        assertThat(rastros(operador, persona)).isZero();
    }
}
