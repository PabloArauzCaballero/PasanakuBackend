package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * CU-25 · la carrera entre el pago y la apertura del expediente, en los dos ordenes, con el proceso real de {@code aportes} y
 * PostgreSQL real: el pago se confirma en la fila de la cuota en el momento justo y {@code garantia} lo lee por HTTP.
 */
class CU25PagoMientrasSeAbreTest extends BaseDeAvisoDeMora {

    @BeforeAll
    static void levantar() throws Exception {
        AportesReal.levantar();
    }

    @AfterAll
    static void apagarTodo() throws Exception {
        AportesReal.apagarTodo();
    }

    private static void pagar(CuotaEnMora cuota) {
        dslFixtura.execute(
                "UPDATE aportes.obligacion_aporte SET estado = 'PAGADO', monto_pagado = 500.00 WHERE id = ?",
                cuota.obligacionId());
    }

    private static UUID empezarAPagar(CuotaEnMora cuota) {
        return (UUID) dslFixtura.fetchValue(
                """
                INSERT INTO aportes.pago (obligacion_id, monto, moneda, canal, estado, fecha_hora_pago, referencia_proveedor,
                                          clave_idempotencia)
                VALUES (?, 500.00, 'BOB', 'BILLETERA_MOVIL', 'EN_PROCESO', now(), 'ref-' || gen_random_uuid(),
                        gen_random_uuid()::text)
                RETURNING id
                """,
                cuota.obligacionId());
    }

    private static void terminarDePagar(CuotaEnMora cuota, UUID pago) {
        dslFixtura.execute(
                """
                INSERT INTO aportes.historial_estado_pago (id, pago_id, estado_anterior, estado_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, 'EN_PROCESO', 'ACREDITADO', 'prueba', now())
                """,
                pago);
        pagar(cuota);
    }

    /** Pregunta al aportes real y hace {@code algo} justo despues de contestar la pregunta numero {@code cual}. */
    private static ObligacionesEnMora yDespuesDeLa(int cual, Runnable algo) throws Exception {
        var real = AportesReal.adaptador();
        var preguntas = new AtomicInteger();
        return id -> {
            var respuesta = real.de(id);
            if (preguntas.incrementAndGet() == cual) {
                algo.run();
            }
            return respuesta;
        };
    }

    @ParameterizedTest(name = "el pago entra {0}")
    @CsvSource({"antes de abrir, 0, 0, 0, 0", "entre abrir y confirmar, 1, 1, 1, 0", "despues de confirmar, 2, 1, 0, 1"
    })
    @DisplayName(
            "concurrencia: quien pago antes de la confirmacion no recibe ni ve nada; quien paga despues, un solo aviso")
    void losDosOrdenes(String cuando, int trasLaPregunta, int abiertos, int anulados, int avisados) throws Exception {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        if (trasLaPregunta == 0) {
            pagar(cuota);
        }

        enDosTransacciones(cuota, c, yDespuesDeLa(trasLaPregunta, () -> pagar(cuota)));
        enDosTransacciones(cuota, c, AportesReal.adaptador());
        retomarEn(3, c, AportesReal.adaptador());

        assertThat(expedientes(cuota.obligacionId())).as(cuando).isEqualTo(abiertos);
        assertThat(anulados(cuota)).as(cuando).isEqualTo(anulados);
        assertThat(avisos(c.usuario())).as(cuando).isEqualTo(avisados);
        assertThat(loQueVeLaPersona(c)).as(cuando).isEqualTo(2L * avisados);
        assertThat(contarPrevios(c.usuario())).as("antecedentes").isEqualTo(avisados);
    }

    @Test
    @DisplayName(
            "concurrencia: si empieza a pagar con el expediente recien abierto, se espera el debito y se anula sin aviso")
    void empiezaAPagarEnElMedio() throws Exception {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var pago = new UUID[1];

        enDosTransacciones(cuota, c, yDespuesDeLa(1, () -> pago[0] = empezarAPagar(cuota)));
        assertThat(esperaDe(cuota)).isEqualTo("POR_CONFIRMAR/PAGO_EN_CURSO");
        assertThat(loQueVeLaPersona(c)).isZero();

        terminarDePagar(cuota, pago[0]);
        retomarEn(3, c, AportesReal.adaptador());
        assertThat(anulados(cuota)).isEqualTo(1);
        assertThat(avisos(c.usuario())).isZero();
        assertThat(loQueVeLaPersona(c)).isZero();
    }
}
