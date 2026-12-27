package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-12 (condicion 286) · mandar dos veces lo mismo con claves distintas avisa; no lo prohibe. Por HTTP y con el rol real. */
class CU12TransferenciaIgualTest extends BaseDeTransferenciaConfirmada {

    private UUID destino;

    @BeforeEach
    void destinoConfirmado() {
        destino = destino();
    }

    private Http mandar(String monto, UUID clave) {
        return transferir(monto, clave, evidencia(destino, monto, clave, UUID.randomUUID()));
    }

    private Http confirmar(String monto, UUID clave, String evidencia) {
        return enviar(
                persona,
                post("/billetera/transferencias"),
                clave,
                """
                {"cuentaOrigenId":"%s","destino":{"tipo":"ALIAS","valor":"ana.qr"},"esOtro":true,
                 "monto":{"monto":"%s","moneda":"BOB"},"concepto":"Almuerzo","evidenciaMfa":"%s"}"""
                        .formatted(billetera, monto, evidencia));
    }

    private UUID hecha(String monto) {
        var r = mandar(monto, UUID.randomUUID());
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("transaccionId").asText());
    }

    private void fueHace(UUID transaccion, int segundos) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.transferencia_p2p SET ejecutada_en = now() - make_interval(secs => ?) WHERE transaccion_id = ?",
                segundos,
                transaccion);
    }

    /** Cuenta, debe y haber de los asientos de esa transaccion. */
    private List<String> asiento(UUID transaccion) {
        return dslFixtura
                .fetch(
                        """
                        SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.asiento_contable a
                          JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id = a.id
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE a.origen_id = ? ORDER BY a.numero, m.debe DESC
                        """,
                        transaccion)
                .map(f -> f.get(0) + " " + f.get(1) + " " + f.get(2));
    }

    @Test
    @DisplayName(
            "Dada una transferencia recién hecha · Cuando se manda otra igual con otra clave · Entonces AP-CU12-25 con cuál es, y no se mueve nada ni se gasta el código · Y si la persona dice que es otra, sale con esa misma clave y el mismo código")
    void avisaYSePuedeConfirmar() {
        UUID primera = hecha("40.00");
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "40.00", clave, UUID.randomUUID());

        var aviso = transferir("40.00", clave, evidencia);
        assertThat(aviso.estado()).isEqualTo(422);
        assertThat(aviso.codigo()).isEqualTo("AP-CU12-25");
        assertThat(aviso.crudo()).contains(primera.toString()).doesNotContain("40.00");
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(consumidas()).isOne();

        var otra = confirmar("40.00", clave, evidencia);
        assertThat(otra.estado()).as(otra.crudo()).isEqualTo(201);
        assertThat(otra.json().path("transaccionId").asText()).isNotEqualTo(primera.toString());
        assertThat(transferir("40.00", clave, null).json().path("transaccionId"))
                .as("repetir la confirmada, aun sin decir que es otra, devuelve la misma")
                .isEqualTo(otra.json().path("transaccionId"));
        assertThat(saldos(billetera)).isEqualTo("920.00/0.00");
        assertThat(saldos(suBilletera)).isEqualTo("80.00/0.00");
    }

    @Test
    @DisplayName(
            "reintento · la clave avisada no se ejecuta sin decir que es otra, tampoco cuando la igual ya no es reciente o se reverso; confirmada, sale una sola vez")
    void claveAvisada() {
        UUID primera = hecha("40.00");
        UUID clave = UUID.randomUUID();
        assertThat(mandar("40.00", clave).codigo()).isEqualTo("AP-CU12-25");
        fueHace(primera, 3600);
        for (int i = 0; i < 3; i++) {
            var otraVez = mandar("40.00", clave);
            assertThat(otraVez.codigo()).isEqualTo("AP-CU12-25");
            assertThat(otraVez.crudo()).as("el aviso dice siempre la misma").contains(primera.toString());
        }
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(consumidas()).isOne();

        String evidencia = evidencia(destino, "40.00", clave, UUID.randomUUID());
        var otra = confirmar("40.00", clave, evidencia);
        assertThat(otra.estado()).isEqualTo(201);
        UUID segunda = UUID.fromString(otra.json().path("transaccionId").asText());
        assertThat(confirmar("40.00", clave, evidencia).json().path("transaccionId"))
                .isEqualTo(otra.json().path("transaccionId"));
        assertThat(saldos(billetera)).isEqualTo("920.00/0.00");
        for (UUID hecha : List.of(primera, segunda)) {
            assertThat(asiento(hecha)).hasSize(2).first().asString().endsWith("40.00 0.00");
            assertThat(asiento(hecha)).last().asString().endsWith("0.00 40.00");
            System.out.println("286 ASIENTO | transaccion=" + hecha + " | cuenta debe haber: " + asiento(hecha));
        }
    }

    @Test
    @DisplayName(
            "rechaza · decir que es otra sin que se haya avisado no saltea el aviso, y lo avisado para un importe no confirma otro")
    void esOtroSinAviso() {
        hecha("40.00");
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "40.00", clave, UUID.randomUUID());
        assertThat(confirmar("40.00", clave, evidencia).codigo()).isEqualTo("AP-CU12-25");
        assertThat(confirmar("41.00", clave, evidencia(destino, "41.00", clave, UUID.randomUUID()))
                        .codigo())
                .isEqualTo("AP-CU12-06");
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(confirmar("40.00", clave, evidencia).estado()).isEqualTo(201);

        UUID nueva = UUID.randomUUID();
        assertThat(confirmar("7.00", nueva, evidencia(destino, "7.00", nueva, UUID.randomUUID()))
                        .estado())
                .as("sin una igual, el campo no molesta")
                .isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("913.00/0.00");
    }

    @Test
    @DisplayName("concurrencia · la misma clave avisada, confirmada seis veces a la vez, sale una sola vez")
    void confirmadaALaVez() throws Exception {
        hecha("40.00");
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "40.00", clave, UUID.randomUUID());
        assertThat(transferir("40.00", clave, evidencia).codigo()).isEqualTo("AP-CU12-25");
        var ids = new java.util.HashSet<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            Callable<Http> una = () -> confirmar("40.00", clave, evidencia);
            for (var f : hilos.invokeAll(java.util.Collections.nCopies(6, una))) {
                ids.add(f.get().json().path("transaccionId").asText());
            }
        }
        assertThat(ids).hasSize(1).doesNotContain("");
        assertThat(saldos(billetera)).isEqualTo("920.00/0.00");
    }

    @Test
    @DisplayName("reintento · con la misma clave no avisa: devuelve la que ya se hizo")
    void mismaClave() {
        UUID clave = UUID.randomUUID();
        var primera = mandar("40.00", clave);

        assertThat(mandar("40.00", clave).json().path("transaccionId"))
                .isEqualTo(primera.json().path("transaccionId"));
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
    }

    @Test
    @DisplayName("reintento · avisa hasta los cinco minutos y despues no; otro importe u otra persona, nunca")
    void cuandoAvisa() {
        UUID una = hecha("40.00");
        assertThat(mandar("40.01", UUID.randomUUID()).estado()).isEqualTo(201);

        fueHace(una, 290);
        assertThat(mandar("40.00", UUID.randomUUID()).codigo()).isEqualTo("AP-CU12-25");
        fueHace(una, 301);
        hecha("40.00");

        UUID tercera = fixtura.usuario();
        fixtura.billetera(tercera, "ESTANDAR", BigDecimal.ZERO);
        aliasDe(tercera);
        destino = destino();
        hecha("40.00");
        assertThat(saldos(billetera)).isEqualTo("839.99/0.00");
    }

    @Test
    @DisplayName("compensa · una reversada no cuenta: la plata volvio; con el reverso solo pedido, sigue avisando")
    void reversada() {
        UUID una = hecha("40.00");
        UUID reverso = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.reverso_transaccion (id, transaccion_original_id, tipo, motivo, estado, autorizada_por)
                VALUES (?, ?, 'ERROR_OPERATIVO', 'prueba', 'SOLICITADO', ?)
                """,
                reverso,
                una,
                fixtura.usuario());
        assertThat(mandar("40.00", UUID.randomUUID()).codigo()).isEqualTo("AP-CU12-25");

        dslFixtura.execute(
                "UPDATE nucleo_financiero.reverso_transaccion SET estado = 'EJECUTADO' WHERE id = ?", reverso);
        hecha("40.00");
    }

    @Test
    @DisplayName("concurrencia · seis iguales a la vez con claves distintas: sale una y las demas avisan")
    void aLaVez() throws Exception {
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> mandar("40.00", UUID.randomUUID()));
        }
        var respuestas = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                respuestas.add(f.get().estado() == 201 ? "SALE" : f.get().codigo());
            }
        }
        assertThat(respuestas)
                .containsOnlyOnce("SALE")
                .filteredOn("AP-CU12-25"::equals)
                .hasSize(5);
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(consumidas()).isOne();
    }
}
