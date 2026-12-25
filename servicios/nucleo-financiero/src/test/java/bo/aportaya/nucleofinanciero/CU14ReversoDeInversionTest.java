package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-14 · un reverso no puede pagar dos veces el mismo capital (R-BIL-39; lo encontro la revision del rescate). Reversar no
 * cambia el estado del original: agrega otra transaccion, y el tope tiene que verla. Por HTTP, con el rol real de la base y
 * dos operadores.
 */
class CU14ReversoDeInversionTest extends BaseDeRescatesReales {

    private UUID inversion(UUID orden) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'INVERSION' AND origen_id = ?",
                        orden)
                .get(0, UUID.class);
    }

    private UUID rescate(UUID orden) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE orden_inversion_id = ? ORDER BY secuencia DESC LIMIT 1",
                        orden)
                .get(0, UUID.class);
    }

    private Http pedir(UUID original) throws Exception {
        return hacer(
                fixtura.usuario(),
                post("/billetera/reversos"),
                """
                {"transaccionOriginalId":"%s","tipo":"ERROR_OPERATIVO","motivo":"Se registro por error, se deshace a pedido"}"""
                        .formatted(original),
                "REVERSO_AUTORIZAR");
    }

    private String solicitar(UUID original) throws Exception {
        var r = pedir(original);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("solicitudId").asText();
    }

    private Http autorizar(String solicitud) throws Exception {
        return hacer(
                fixtura.usuario(),
                post("/billetera/reversos/" + solicitud + "/autorizacion"),
                "{}",
                "REVERSO_AUTORIZAR");
    }

    private Http reversar(UUID original) throws Exception {
        return autorizar(solicitar(original));
    }

    /** La otra persona, que no tuvo nada que ver, cobra lo suyo. */
    private void laOtraCobraSusMil() throws Exception {
        var r = rescatar(suBilletera, "1000.00", ordenDeOtra);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(saldos(suBilletera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName(
            "Dada una inversión de 1000 ya rescatada · Cuando dos personas la reversan · Entonces se rechaza con AP-CU14-07 y la custodia conserva lo ajeno")
    void rescatadaNoSeReversa() throws Exception {
        assertThat(rescatar(billetera, "1000.00", ordenDePersona).estado()).isEqualTo(200);

        var reverso = reversar(inversion(ordenDePersona));

        assertThat(reverso.estado()).as(reverso.crudo()).isEqualTo(422);
        assertThat(reverso.codigo()).isEqualTo("AP-CU14-07");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        laOtraCobraSusMil();
    }

    @Test
    @DisplayName("rechaza · con un rescate parcial tampoco se reversa la inversión entera (AP-CU14-07)")
    void rescatadaEnParte() throws Exception {
        assertThat(rescatar(billetera, "0.01", ordenDePersona).estado()).isEqualTo(200);

        assertThat(reversar(inversion(ordenDePersona)).codigo()).isEqualTo("AP-CU14-07");
        assertThat(saldos(billetera)).isEqualTo("0.01/0.00");
    }

    @Test
    @DisplayName("rechaza · una inversión reversada ya no tiene capital que rescatar (AP-CU12-18)")
    void reversadaNoSeRescata() throws Exception {
        assertThat(reversar(inversion(ordenDePersona)).estado()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        assertThat(rescatar(billetera, "1000.00", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
        assertThat(rescatar(billetera, "0.01", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        laOtraCobraSusMil();
    }

    @Test
    @DisplayName("concurrencia · rescatar y reversar la misma inversión a la vez, quince veces: siempre paga uno solo")
    void aLaVez() throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (int ronda = 0; ronda < 15; ronda++) {
                UUID quien = fixtura.usuario();
                UUID cuenta = fixtura.billetera(quien, "ESTANDAR", BigDecimal.ZERO);
                fixtura.acreditar(cuenta, new BigDecimal("1000.00"));
                UUID orden = invertir(quien, cuenta, "1000.00");
                String solicitud = solicitar(inversion(orden));

                List<Callable<Http>> juntos =
                        List.of(() -> rescatar(cuenta, "1000.00", orden), () -> autorizar(solicitud));
                var respuestas = hilos.invokeAll(juntos);
                var rescate = respuestas.get(0).get();
                var reverso = respuestas.get(1).get();

                assertThat(saldos(cuenta))
                        .as("ronda " + ronda + ": " + rescate.crudo() + reverso.crudo())
                        .isEqualTo("1000.00/0.00");
                boolean ganoElRescate = rescate.estado() == 200;
                assertThat(ganoElRescate ? reverso.codigo() : rescate.codigo())
                        .isEqualTo(ganoElRescate ? "AP-CU14-07" : "AP-CU12-18");
            }
        }
    }

    @Test
    @DisplayName(
            "Dado un rescate de 1000 reversado por error · Cuando se vuelve a rescatar · Entonces se acreditan los 1000 y ni un centavo más")
    void rescateReversado() throws Exception {
        assertThat(rescatar(billetera, "1000.00", ordenDePersona).estado()).isEqualTo(200);
        assertThat(reversar(rescate(ordenDePersona)).estado()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");

        assertThat(rescatar(billetera, "1000.01", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
        assertThat(rescatar(billetera, "1000.00", ordenDePersona).estado()).isEqualTo(200);
        assertThat(rescatar(billetera, "0.01", ordenDePersona).codigo()).isEqualTo("AP-CU12-18");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        laOtraCobraSusMil();
    }

    @Test
    @DisplayName(
            "rechaza · reversar el reverso de un rescate no paga de nuevo ese capital, que ya se volvió a rescatar (R-BIL-53)")
    void reversoDelReverso() throws Exception {
        rescatar(billetera, "1000.00", ordenDePersona);
        UUID primero = rescate(ordenDePersona);
        assertThat(reversar(primero).estado()).isEqualTo(201);
        assertThat(rescatar(billetera, "1000.00", ordenDePersona).estado()).isEqualTo(200);
        UUID reverso = dslFixtura
                .fetchOne(
                        "SELECT transaccion_reverso_id FROM nucleo_financiero.reverso_transaccion WHERE transaccion_original_id = ?",
                        primero)
                .get(0, UUID.class);

        assertThat(pedir(reverso).codigo()).isEqualTo("AP-CU14-01");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName(
            "rechaza por R-BIL-39: la base tampoco acepta, sin pasar por el servicio, el reverso de una inversión rescatada")
    void laBaseLoRechaza() throws Exception {
        rescatar(billetera, "1000.00", ordenDePersona);
        rescatar(suBilletera, "1000.00", ordenDeOtra); // una transaccion cualquiera que haga de espejo

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO nucleo_financiero.reverso_transaccion
                            (transaccion_original_id, transaccion_reverso_id, autorizada_por, tipo, motivo, monto_reversado, estado)
                        VALUES (?, ?, ?, 'ERROR_OPERATIVO', 'Reverso escrito por fuera del servicio', 1000, 'EJECUTADO')
                        """,
                        inversion(ordenDePersona),
                        rescate(ordenDeOtra),
                        fixtura.usuario()))
                .hasMessageContaining("R-BIL-39");
    }
}
