package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-12 · transferir entre personas pide siempre segundo factor. Por HTTP, con el rol real y el validador real. */
class CU12TransferenciaConfirmadaTest extends BaseDeTransferenciaConfirmada {

    @Test
    @DisplayName(
            "Dada una transferencia a otra persona · Cuando quien la envía la confirma con su segundo factor · Entonces se hace una vez y la evidencia queda gastada · Y repetir la misma clave devuelve la misma transferencia sin pedir otra")
    void confirmada() {
        UUID clave = UUID.randomUUID();
        UUID destino = destino();
        assertThat(destino).isEqualTo(DestinoDeConfirmacion.deTransferencia(suBilletera));

        var hecha = transferir("40.00", clave, evidencia(destino, "40.00", clave, UUID.randomUUID()));

        assertThat(hecha.estado()).as(hecha.crudo()).isEqualTo(201);
        var otraVez = transferir("40.00", clave, null);
        assertThat(otraVez.estado()).as(otraVez.crudo()).isEqualTo(201);
        assertThat(otraVez.json().path("transaccionId")).isEqualTo(hecha.json().path("transaccionId"));
        assertThat(transferir("41.00", clave, null).codigo()).isEqualTo("AP-CU12-06");
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(saldos(suBilletera)).isEqualTo("40.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · sin evidencia AP-CU12-15; vencida, usada, de otro importe, clave o persona AP-CU12-16")
    void sinConfirmar() {
        UUID clave = UUID.randomUUID();
        UUID destino = destino();
        assertThat(transferir("40.00", clave, null).codigo()).isEqualTo("AP-CU12-15");
        assertThat(transferir("40.00", clave, "  ").codigo()).isEqualTo("AP-CU12-15");
        UUID usada = UUID.randomUUID();
        UUID otraClave = UUID.randomUUID();
        assertThat(transferir("1.00", otraClave, evidencia(destino, "1.00", otraClave, usada))
                        .estado())
                .isEqualTo(201);
        String correcta = new LigaduraDeRetiro(
                        Proposito.TRANSFERENCIA, billetera, destino, EscenarioDeRetiro.bob("40.00"), clave.toString())
                .huella();
        for (String mala : new String[] {
            identidad.ligadaVencida("TRANSFERENCIA", persona, correcta),
            identidad.ligada("TRANSFERENCIA", persona, usada, correcta),
            identidad.ligada("TRANSFERENCIA", UUID.randomUUID(), UUID.randomUUID(), correcta),
            evidencia(destino, "4.00", clave, UUID.randomUUID()),
            evidencia(destino, "40.00", UUID.randomUUID(), UUID.randomUUID()),
            evidencia(UUID.randomUUID(), "40.00", clave, UUID.randomUUID()),
            identidad.correcto(persona),
            "inventada"
        }) {
            assertThat(transferir("40.00", clave, mala).codigo()).isEqualTo("AP-CU12-16");
        }
        assertThat(saldos(billetera)).isEqualTo("999.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · el alias pasa a ser de otra persona despues de confirmar: no se le manda a nadie")
    void aliasQueCambia() {
        UUID clave = UUID.randomUUID();
        String confirmada = evidencia(destino(), "40.00", clave, UUID.randomUUID());
        UUID intrusa = fixtura.usuario();
        UUID billeteraIntrusa = fixtura.billetera(intrusa, "ESTANDAR", BigDecimal.ZERO);
        aliasDe(intrusa);

        assertThat(transferir("40.00", clave, confirmada).codigo()).isEqualTo("AP-CU12-16");
        assertThat(saldos(billeteraIntrusa)).isEqualTo("0.00/0.00");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(consumidas()).isZero();
        otros.contesta(COMPANERO, 200, "{\"resultado\":\"NINGUNA\"}");
        assertThat(enviar(
                                persona,
                                post("/billetera/transferencias/destino"),
                                null,
                                "{\"tipo\":\"ALIAS\",\"valor\":\"nadie\"}")
                        .codigo())
                .isEqualTo("AP-CU12-02");
    }

    @Test
    @DisplayName(
            "rechaza · entre ver a quien va y confirmar aparece otra persona con ese nombre: no se manda nada, y una app vieja tampoco elige")
    void aliasQueDejaDeSerDeUna() {
        UUID clave = UUID.randomUUID();
        String confirmada = evidencia(destino(), "40.00", clave, UUID.randomUUID());
        otros.contesta(COMPANERO, 200, "{\"resultado\":\"VARIAS\"}");

        for (String evidencia : new String[] {confirmada, null}) {
            var r = transferir("40.00", clave, evidencia);
            assertThat(r.codigo()).isEqualTo("AP-CU12-20");
            assertThat(r.crudo()).contains("No se mando nada");
        }
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(consumidas()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · con dos personas de ese nombre no se le manda a ninguna; elegida de la lista, se ve quien es y en que grupo")
    void nombreRepetido() {
        otros.contesta(COMPANERO, 200, "{\"resultado\":\"VARIAS\"}");
        assertThat(aQuien("ALIAS", "Ana").codigo()).isEqualTo("AP-CU12-20");
        assertThat(transferir("40.00", UUID.randomUUID(), "cualquiera").codigo())
                .isEqualTo("AP-CU12-20");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        UUID elegida = fixtura.usuario();
        fixtura.billetera(elegida, "ESTANDAR", BigDecimal.ZERO);
        otros.contesta(
                COMPANERO,
                200,
                "{\"resultado\":\"UNA\",\"usuarioId\":\"" + elegida
                        + "\",\"nombreEnElGrupo\":\"Ana\",\"grupoNombre\":\"Los lunes\"}");
        var destino = aQuien("PARTICIPANTE", UUID.randomUUID().toString());
        assertThat(destino.estado()).as(destino.crudo()).isEqualTo(200);
        assertThat(destino.json().path("nombreEnElGrupo").asText()).isEqualTo("Ana");
        assertThat(destino.json().path("grupoNombre").asText()).isEqualTo("Los lunes");
        assertThat(destino.crudo()).doesNotContain(elegida.toString());

        otros.contesta(COMPANERO, 200, "{\"resultado\":\"NINGUNA\"}");
        assertThat(aQuien("PARTICIPANTE", UUID.randomUUID().toString()).codigo())
                .isEqualTo("AP-CU12-02");
    }

    private Http aQuien(String tipo, String valor) {
        return enviar(
                persona,
                post("/billetera/transferencias/destino"),
                null,
                "{\"tipo\":\"%s\",\"valor\":\"%s\"}".formatted(tipo, valor));
    }

    @Test
    @DisplayName("compensa · sin saldo no se transfiere ni se gasta la evidencia; con saldo, la misma sirve")
    void noSeGasta() {
        UUID clave = UUID.randomUUID();
        String confirmada = evidencia(destino(), "1000.50", clave, UUID.randomUUID());
        assertThat(transferir("1000.50", clave, confirmada).codigo()).isEqualTo("AP-CU12-01");
        assertThat(consumidas()).isZero();
        fixtura.acreditar(billetera, new BigDecimal("0.50"));
        assertThat(transferir("1000.50", clave, confirmada).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("concurrencia · ocho envios de la misma transferencia confirmada: una sola, y los ocho la ven")
    void aLaVez() throws Exception {
        UUID clave = UUID.randomUUID();
        String confirmada = evidencia(destino(), "15.00", clave, UUID.randomUUID());
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> transferir("15.00", clave, confirmada));
        }
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
            }
        }
        assertThat(saldos(billetera)).isEqualTo("985.00/0.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · si grupos no contesta, dice que no se pudo comprobar (AP-CU12-19), no que el destino no existe")
    void noSePudoComprobar() {
        otros.contesta(COMPANERO, 503, "{}");
        assertThat(transferir("10.00", UUID.randomUUID(), null).codigo()).isEqualTo("AP-CU12-19");
        assertThat(consultarDestino().codigo()).isEqualTo("AP-CU12-19");

        otros.contesta(COMPANERO, 200, "{\"resultado\":\"NINGUNA\"}");
        otros.contesta(ALIAS, 200, "{\"existe\":false}");
        assertThat(transferir("10.00", UUID.randomUUID(), null).codigo()).isEqualTo("AP-CU12-02");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("rechaza · transferirse a una misma (AP-CU12-21): ni se confirma ni queda una transaccion")
    void aUnaMisma() {
        aliasDe(persona);
        assertThat(consultarDestino().codigo()).isEqualTo("AP-CU12-21");
        assertThat(transferir("1.00", UUID.randomUUID(), null).codigo()).isEqualTo("AP-CU12-21");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'TRANSFERENCIA_P2P' AND iniciada_por = ?",
                        persona))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · importe cero (AP-CU12-22) y un concepto con caracteres de control (400 en ese campo)")
    void importeCeroYTextoInvalido() {
        assertThat(transferir("0.00", UUID.randomUUID(), null).codigo()).isEqualTo("AP-CU12-22");
        var texto = enviar(
                persona,
                post("/billetera/transferencias"),
                UUID.randomUUID(),
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                 "monto":{"monto":"1.00","moneda":"BOB"},"concepto":"Al\\u0000muerzo"}"""
                        .formatted(billetera));
        assertThat(texto.estado()).as(texto.crudo()).isEqualTo(400);
        assertThat(texto.crudo()).contains("concepto");
    }

    @Test
    @DisplayName(
            "Dada una transferencia cuyo destino es un grupo · Cuando se consulta el destino o se envía · Entonces se rechaza con AP-CU12-24 y no se mueve saldo · Y repetir la clave de una hecha antes devuelve la original")
    void aUnGrupo() {
        UUID vieja = UUID.randomUUID();
        var hecha = transferir("5.00", vieja, evidencia(destino(), "5.00", vieja, UUID.randomUUID()));
        assertThat(hecha.estado()).as(hecha.crudo()).isEqualTo(201);
        // La billetera que la recibio pasa a ser la de un grupo: asi quedo una transferencia de antes del corte.
        UUID obligacion = obligaciones.obligacionDeAporte(persona);
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.cuenta_billetera
                   SET tipo = 'GRUPO', usuario_id = NULL,
                       grupo_id = (SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?)
                 WHERE id = ?
                """,
                obligacion,
                suBilletera);
        String grupo = dslFixtura
                .fetchOne("SELECT grupo_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", suBilletera)
                .get(0)
                .toString();

        var consulta = enviar(
                persona,
                post("/billetera/transferencias/destino"),
                null,
                "{\"tipo\":\"GRUPO\",\"valor\":\"" + grupo + "\"}");
        assertThat(consulta.codigo()).isEqualTo("AP-CU12-24");
        UUID nueva = UUID.randomUUID();
        UUID destino = DestinoDeConfirmacion.deTransferencia(suBilletera);
        String confirmada = evidencia(destino, "7.00", nueva, UUID.randomUUID());
        assertThat(aGrupo(grupo, "7.00", nueva, null).codigo()).isEqualTo("AP-CU12-24");
        assertThat(aGrupo(grupo, "7.00", nueva, confirmada).codigo()).isEqualTo("AP-CU12-24");
        assertThat(aGrupo(UUID.randomUUID().toString(), "7.00", nueva, null).codigo())
                .isEqualTo("AP-CU12-24");
        assertThat(saldos(billetera)).isEqualTo("995.00/0.00");
        assertThat(saldos(suBilletera)).isEqualTo("5.00/0.00");
        assertThat(consumidas()).isEqualTo(1);

        var repetida = aGrupo(grupo, "5.00", vieja, null);
        assertThat(repetida.estado()).as(repetida.crudo()).isEqualTo(201);
        assertThat(repetida.json().path("transaccionId").asText())
                .isEqualTo(hecha.json().path("transaccionId").asText());
        assertThat(saldos(billetera)).isEqualTo("995.00/0.00");
    }

    private Http aGrupo(String grupo, String monto, UUID clave, String evidencia) {
        String mfa = evidencia == null ? "" : ",\"evidenciaMfa\":\"" + evidencia + "\"";
        return enviar(
                persona,
                post("/billetera/transferencias"),
                clave,
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"GRUPO","valor":"%s"},
                 "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Almuerzo"%s}"""
                        .formatted(billetera, grupo, monto, mfa));
    }

    private Http consultarDestino() {
        return enviar(
                persona, post("/billetera/transferencias/destino"), null, "{\"tipo\":\"ALIAS\",\"valor\":\"ana.qr\"}");
    }
}
