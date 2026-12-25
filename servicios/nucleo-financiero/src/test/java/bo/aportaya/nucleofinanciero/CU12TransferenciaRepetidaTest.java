package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import bo.aportaya.plataforma.pruebas.Espera;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-12 (condicion 181) · repetir una transferencia con la misma clave no depende de volver a resolver el nombre. */
class CU12TransferenciaRepetidaTest extends BaseDeTransferenciaConfirmada {

    private static final int SIN_RESPUESTA = 0;

    /** Lo que contesta {@code grupos}; {@link #SIN_RESPUESTA}: tarda mas que lo que se le espera. */
    private void contesta(int estado) {
        if (estado == SIN_RESPUESTA) {
            otros.respuestas.put(ALIAS, new OtrosServicios.Respuesta(200, "{\"existe\":false}", 6_000));
        } else {
            otros.contesta(ALIAS, estado, "{}");
        }
    }

    @Test
    @DisplayName(
            "reintento · ya se hizo y se perdio la respuesta: aunque grupos no conteste, o el nombre ya no sea de una sola persona, sale el mismo comprobante y un solo debito")
    void reintentoSinPoderResolver() {
        UUID clave = UUID.randomUUID();
        var original = transferir("40.00", clave, evidencia(destino(), "40.00", clave, UUID.randomUUID()));
        assertThat(original.estado()).as(original.crudo()).isEqualTo(201);

        for (int grupos : new int[] {500, 503, 404, 422, SIN_RESPUESTA}) {
            contesta(grupos);
            var otra = transferir("40.00", clave, null);
            assertThat(otra.estado()).as(grupos + otra.crudo()).isEqualTo(201);
            assertThat(otra.json().path("transaccionId"))
                    .isEqualTo(original.json().path("transaccionId"));
            assertThat(otra.json().path("destinatarioId"))
                    .isEqualTo(original.json().path("destinatarioId"));
        }
        assertThat(transferir("41.00", clave, null).codigo()).as("otro importe").isEqualTo("AP-CU12-06");
        UUID intrusa = fixtura.usuario();
        fixtura.billetera(intrusa, "ESTANDAR", BigDecimal.ZERO);
        aliasDe(intrusa);
        assertThat(transferir("40.00", clave, null).json().path("destinatarioId"))
                .as("el nombre hoy es de otra: el comprobante es el de quien recibio")
                .isEqualTo(original.json().path("destinatarioId"));
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'TRANSFERENCIA_P2P' AND iniciada_por = ?",
                        persona))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · grupos no contesta y no habia transferencia: 503 para reintentar, no «ese destino no existe»")
    void gruposNoContesta() {
        otros.contesta(ALIAS, 500, "{}");
        var r = transferir("40.00", UUID.randomUUID(), null);

        assertThat(r.estado()).isEqualTo(503);
        assertThat(r.codigo()).isEqualTo("AP-CU12-21");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(consumidas()).isZero();
    }

    @Test
    @DisplayName(
            "concurrencia · el reintento llega con la primera sin confirmar y el nombre ya repetido: espera, y sale el mismo comprobante")
    void reintentoConLaPrimeraEnCurso() throws Exception {
        UUID clave = UUID.randomUUID();
        String confirmada = evidencia(destino(), "40.00", clave, UUID.randomUUID());
        // Otra transaccion tiene la billetera: la primera queda adentro de la suya, con el candado de la clave, sin confirmar.
        try (var pool = Executors.newFixedThreadPool(2);
                var tapon = conexion()) {
            tapon.setAutoCommit(false);
            try (var s = tapon.prepareStatement(
                    "SELECT 1 FROM nucleo_financiero.cuenta_billetera WHERE id = ? FOR UPDATE")) {
                s.setObject(1, billetera);
                s.execute();
            }
            var primera = pool.submit(() -> transferir("40.00", clave, confirmada));
            esperando(1);
            contesta(422);
            var reintento = pool.submit(() -> transferir("40.00", clave, null));
            esperando(2);
            tapon.rollback();

            assertThat(primera.get().estado()).isEqualTo(201);
            assertThat(reintento.get().json().path("transaccionId"))
                    .as(reintento.get().crudo())
                    .isEqualTo(primera.get().json().path("transaccionId"));
        }
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
    }

    private void esperando(int cuantas) {
        Espera.hasta(
                Duration.ofSeconds(20),
                Duration.ofMillis(50),
                cuantas + " esperando un candado",
                () -> contar("SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock'") == cuantas);
    }

    @Test
    @DisplayName("rls · la clave de otra persona no devuelve nada suyo")
    void claveDeOtra() {
        UUID clave = UUID.randomUUID();
        var original = transferir("40.00", clave, evidencia(destino(), "40.00", clave, UUID.randomUUID()));
        assertThat(original.estado()).isEqualTo(201);
        contesta(404);

        persona = fixtura.usuario();
        billetera = fixtura.billetera(persona, "ESTANDAR", BigDecimal.ZERO);
        var ajena = transferir("40.00", clave, null);

        assertThat(ajena.codigo()).isEqualTo("AP-CU12-02");
        assertThat(ajena.crudo())
                .doesNotContain(original.json().path("transaccionId").asText());
    }
}
