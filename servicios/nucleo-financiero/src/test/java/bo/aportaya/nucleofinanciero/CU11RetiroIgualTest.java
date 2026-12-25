package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-11 (condicion 181) · pedir dos veces el mismo retiro con claves distintas avisa; no lo prohibe. Por HTTP y con el rol real. */
class CU11RetiroIgualTest extends BaseConRolReal {

    private UUID destino;

    @BeforeEach
    void cuenta() {
        destino = cuentaDeCobroLista();
    }

    private Http pedir(String monto, UUID clave, boolean esOtro) {
        return enviar(
                persona,
                post("/billetera/retiros"),
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"instrumentoDestinoId":"%s",
                 "evidenciaMfa":"%s","esOtro":%s}"""
                        .formatted(billetera, monto, destino, evidencia(destino, monto, clave), esOtro));
    }

    private UUID pedido(String monto) {
        var r = pedir(monto, UUID.randomUUID(), false);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return UUID.fromString(r.json().path("ordenRetiroId").asText());
    }

    private void queda(UUID orden, String estado, int haceMinutos) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_retiro SET estado = ?, solicitada_en = now() - make_interval(mins => ?) WHERE id = ?",
                estado,
                haceMinutos,
                orden);
    }

    @Test
    @DisplayName(
            "Dado un retiro recién pedido · Cuando se pide otro igual con otra clave · Entonces AP-CU11-25 con cuál es, y no se aparta nada · Y si la persona dice que es otro, sale con esa misma clave y el mismo código")
    void avisaYSePuedeConfirmar() {
        UUID primero = pedido("100.00");
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "100.00", clave);

        var aviso = retirar(destino, "100.00", clave, evidencia);
        assertThat(aviso.estado()).isEqualTo(422);
        assertThat(aviso.codigo()).isEqualTo("AP-CU11-25");
        assertThat(aviso.crudo()).contains(primero.toString()).doesNotContain("100.00");
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");

        var otro = enviar(
                persona,
                post("/billetera/retiros"),
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"100.00","moneda":"BOB"},"instrumentoDestinoId":"%s",
                 "evidenciaMfa":"%s","esOtro":true}"""
                        .formatted(billetera, destino, evidencia));
        assertThat(otro.estado()).as(otro.crudo()).isEqualTo(201);
        assertThat(otro.json().path("ordenRetiroId").asText()).isNotEqualTo(primero.toString());
        assertThat(saldos(billetera)).isEqualTo("800.00/200.00");
    }

    @Test
    @DisplayName(
            "reintento · otro importe no avisa; en camino avisa aunque sea viejo; pagado, solo diez minutos; rechazado, nunca")
    void cuandoAvisa() {
        UUID uno = pedido("50.00");
        assertThat(pedir("50.01", UUID.randomUUID(), false).estado()).isEqualTo(201);

        queda(uno, "EN_PROCESO", 600);
        assertThat(pedir("50.00", UUID.randomUUID(), false).codigo()).isEqualTo("AP-CU11-25");
        queda(uno, "PAGADA", 9);
        assertThat(pedir("50.00", UUID.randomUUID(), false).codigo()).isEqualTo("AP-CU11-25");
        queda(uno, "RECHAZADA", 1);
        UUID dos = pedido("50.00");
        queda(dos, "PAGADA", 11);
        assertThat(pedir("50.00", UUID.randomUUID(), false).estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("reintento · con la misma clave no avisa: devuelve la orden que ya existe")
    void mismaClave() {
        UUID clave = UUID.randomUUID();
        var primera = pedir("100.00", clave, false);
        var otra = pedir("100.00", clave, false);

        assertThat(otra.json().path("ordenRetiroId")).isEqualTo(primera.json().path("ordenRetiroId"));
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    @Test
    @DisplayName("concurrencia · seis iguales a la vez con claves distintas: sale uno y los demas avisan")
    void aLaVez() throws Exception {
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 6; i++) {
            tareas.add(() -> pedir("100.00", UUID.randomUUID(), false));
        }
        var respuestas = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(6)) {
            for (var f : hilos.invokeAll(tareas)) {
                respuestas.add(f.get().estado() == 201 ? "SALE" : f.get().codigo());
            }
        }
        assertThat(respuestas)
                .containsOnlyOnce("SALE")
                .filteredOn("AP-CU11-25"::equals)
                .hasSize(5);
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }
}
