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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-12 · transferir entre personas pide siempre segundo factor. Por HTTP, con el rol real y el validador real. */
class CU12TransferenciaConfirmadaTest extends BaseConRolReal {

    private static final String COMPANERO = "/grupos/participantes/companero";

    private UUID suBilletera;

    @BeforeEach
    void destinatario() {
        UUID recibe = fixtura.usuario();
        suBilletera = fixtura.billetera(recibe, "ESTANDAR", BigDecimal.ZERO);
        aliasDe(recibe);
    }

    private void aliasDe(UUID quien) {
        otros.contesta(COMPANERO, 200, "{\"resultado\":\"UNA\",\"usuarioId\":\"" + quien + "\"}");
    }

    private Http transferir(String monto, UUID clave, String evidencia) {
        String mfa = evidencia == null ? "" : ",\"evidenciaMfa\":\"" + evidencia + "\"";
        return enviar(
                persona,
                post("/billetera/transferencias"),
                clave,
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},
                 "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Almuerzo"%s}"""
                        .formatted(billetera, monto, mfa));
    }

    private String evidencia(UUID destino, String monto, UUID clave, UUID jti) {
        return identidad.ligada(
                "TRANSFERENCIA",
                persona,
                jti,
                new LigaduraDeRetiro(
                                Proposito.TRANSFERENCIA,
                                billetera,
                                destino,
                                EscenarioDeRetiro.bob(monto),
                                clave.toString())
                        .huella());
    }

    private UUID destino() {
        var r = enviar(
                persona, post("/billetera/transferencias/destino"), null, "{\"tipo\":\"ALIAS\",\"valor\":\"ana.qr\"}");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("destinatario").asText()).startsWith("****").hasSize(8);
        return UUID.fromString(r.json().path("destinoDeConfirmacion").asText());
    }

    private int consumidas() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ? AND proposito = 'TRANSFERENCIA'",
                persona);
    }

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
}
