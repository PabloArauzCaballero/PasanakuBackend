package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** CU-11 · el mismo retiro enviado varias veces a la vez, y que pasa con la evidencia cuando el retiro no sale. */
@ExtendWith(OutputCaptureExtension.class)
class CU11RetiroSimultaneoTest extends BaseConRolReal {

    private int consumidas() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?", persona);
    }

    @RepeatedTest(5)
    @DisplayName("concurrencia · ocho envios del mismo retiro con la misma evidencia: ocho 201 con la misma orden")
    void ochoALaVez() throws Exception {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "100.00", clave);
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> retirar(destino, "100.00", clave, evidencia));
        }
        var ordenes = new ArrayList<String>();
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
                ordenes.add(f.get().json().path("ordenRetiroId").asText());
            }
        }
        assertThat(ordenes).hasSize(8).containsOnly(ordenes.get(0));
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    @RepeatedTest(5)
    @DisplayName(
            "concurrencia · la misma clave a la vez, unos con la evidencia buena y otros con una mala: una orden y ninguno se traba")
    void buenosYMalosALaVez() throws Exception {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String buena = evidencia(destino, "100.00", clave);
        String deOtroImporte = evidencia(destino, "99.00", clave);
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 8; i++) {
            String esta = i % 2 == 0 ? buena : deOtroImporte;
            tareas.add(() -> retirar(destino, "100.00", clave, esta));
        }
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado() == 201
                                || "AP-CU11-07".equals(f.get().codigo()))
                        .as(f.get().crudo())
                        .isTrue();
            }
        }
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");
    }

    @Test
    @DisplayName("compensa · un retiro rechazado no gasta la evidencia: con saldo, la misma sirve")
    void rechazadoNoLaGasta() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "1000.50", clave);

        assertThat(retirar(destino, "1000.50", clave, evidencia).codigo()).isEqualTo("AP-CU11-01");
        assertThat(consumidas()).isZero();
        fixtura.acreditar(billetera, new BigDecimal("0.50"));

        assertThat(retirar(destino, "1000.50", clave, evidencia).estado()).isEqualTo(201);
        assertThat(consumidas()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · una evidencia ya usada en otro retiro (AP-CU11-07)")
    void yaUsada() {
        UUID destino = cuentaDeCobroLista();
        UUID jti = UUID.randomUUID();
        for (String esperado : new String[] {"", "AP-CU11-07"}) {
            String monto = esperado.isEmpty() ? "10.00" : "11.00";
            UUID clave = UUID.randomUUID();
            var ligadura = new bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro(
                    billetera, destino, EscenarioDeRetiro.bob(monto), clave.toString());
            var r = retirar(destino, monto, clave, identidad.ligada(persona, jti, ligadura.huella()));
            assertThat(r.codigo()).isEqualTo(esperado);
        }
        assertThat(saldos(billetera)).isEqualTo("990.00/10.00");
    }

    @Test
    @DisplayName(
            "rechaza · escribir en el registro el importe o la evidencia de un retiro, hasta que se paga (regla 90.2.1)")
    void registroSinImportes(CapturedOutput registro) {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "73.19", clave);
        UUID orden = UUID.fromString(retirar(destino, "73.19", clave, evidencia)
                .json()
                .path("ordenRetiroId")
                .asText());
        assertThat(enviar(
                                persona,
                                "/pagos-de-prueba/retiros/" + orden + "/desembolso",
                                UUID.randomUUID(),
                                "{\"resultado\":\"PAGADO\"}")
                        .estado())
                .isEqualTo(200);

        assertThat(registro.getAll()).contains("CU-24 · Asiento contable registrado");
        assertThat(registro.getAll()).doesNotContain("73.19").doesNotContain(evidencia);
    }
}
