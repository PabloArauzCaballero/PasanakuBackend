package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-UIF-23 · una cotizacion que llega tarde. El umbral de cargas es 1.000 dolares en 3 dias; el dia 0 es el 2026-11-10.
 * Valores sinteticos.
 */
class CotizacionTardiaRepositorioTest extends EscenarioDeCorreccion {

    @Test
    @DisplayName("cargada para un dia viejo que esperaba, mide lo pendiente y vuelve a medir las ventanas posteriores")
    void cargaDeUnDiaViejo() {
        UUID esperando = cargar("4800.00", "BOB", 0);
        UUID posterior = cargar("400.00", "USD", 1);
        assertThat(estado(esperando)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        assertThat(registradas("PCC-01")).isEmpty();

        cotizacion("2026-11-10", "8.00");
        puestaAlDia().ejecutar();

        assertThat(estado(esperando)).isEqualTo("EVALUADA");
        assertThat(registradas("PCC-01")).containsExactly(posterior);
        assertThat(faltantes()).isZero();
    }

    @Test
    @DisplayName("lo ya revisado no se vuelve a leer: la marca avanza, y al arrancar de nuevo se mira todo")
    void marcaDeLoRevisado() {
        cotizacion("2026-11-10", "70.00");
        UUID corta = cargar("7000.00", "BOB", 0);
        var trabajo = puestaAlDia();
        trabajo.ejecutar();

        // Una carga con fecha anterior a la marca: el mismo trabajo ya no la mira.
        corregir("2026-11-10", "7.00");
        dslFixtura.execute("UPDATE catalogo.tipo_cambio SET cargado_en = now() - interval '45 days'");
        assertThat(trabajo.ejecutar().corregidas()).isZero();
        // Uno recien arrancado no tiene marca y la encuentra.
        assertThat(puestaAlDia().ejecutar().corregidas()).isEqualTo(1);
        // Y una cargada ahora la ve tambien el que ya tenia marca.
        corregir("2026-11-10", "14.00");
        assertThat(trabajo.ejecutar().corregidas()).isEqualTo(1);
        assertThat(medidas(corta)).containsExactly("100.00 -> 1000.00", "1000.00 -> 500.00");
    }

    @Test
    @DisplayName("una correccion que no se aplico en mas de un mes no se pierde")
    void correccionVieja() {
        cotizacion("2026-11-10", "70.00");
        UUID corta = cargar("7000.00", "BOB", 0);
        corregir("2026-11-10", "7.00");
        dslFixtura.execute("UPDATE catalogo.tipo_cambio SET cargado_en = now() - interval '45 days'");

        puestaAlDia().ejecutar();

        assertThat(medidas(corta)).containsExactly("100.00 -> 1000.00");
        assertThat(registradas("PCC-01")).containsExactly(corta);
    }

    @Test
    @DisplayName(
            "R-UIF-22 · lo medido antes de la regla se sigue pudiendo cotejar, y nada pasa a medido sin cotizacion")
    void loViejoSeCoteja() {
        UUID vieja = UUID.randomUUID();
        // Como quedo antes de la regla: con los disparadores apagados solo para sembrarla.
        dslFixtura.transaction(t -> {
            t.dsl().execute("SET LOCAL session_replication_role = replica");
            t.dsl()
                    .execute(
                            """
                            INSERT INTO cumplimiento.operacion_evaluada_uif
                                (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                                 tipo_cambio_aplicado, monto_equivalente_usd, fecha_operacion, ocurrida_en, estado, evaluada_en)
                            VALUES (?, 1, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 100, 'BOB', 0.14, 14,
                                    DATE '2026-01-10', now(), 'EVALUADA', now())
                            """,
                            vieja);
        });
        assertThat(dslFixtura.execute(
                        "UPDATE cumplimiento.operacion_evaluada_uif SET cotejada_en = now() WHERE transaccion_id = ?",
                        vieja))
                .isEqualTo(1);

        UUID enDolares = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.operacion_evaluada_uif
                    (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                     tipo_cambio_aplicado, monto_equivalente_usd, fecha_operacion, ocurrida_en, estado, evaluada_en)
                VALUES (?, 3, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 100, 'USD', 1, 100, DATE '2026-01-10', now(),
                        'EVALUADA', now())
                """,
                enDolares);
        assertThat(rechazaLaBase(
                        "UPDATE cumplimiento.operacion_evaluada_uif SET moneda = 'BOB' WHERE transaccion_id = ?",
                        enDolares))
                .contains("R-UIF-22");

        UUID pendiente = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO cumplimiento.operacion_evaluada_uif
                    (transaccion_id, secuencia, usuario_id, tipo_transaccion, concepto_operacion, monto, moneda,
                     fecha_operacion, ocurrida_en, estado)
                VALUES (?, 2, gen_random_uuid(), 'RECARGA', 'CARGA_BILLETERA', 100, 'BOB', DATE '2026-01-10', now(),
                        'PENDIENTE_TIPO_CAMBIO')
                """,
                pendiente);
        assertThat(rechazaLaBase(
                        """
                        UPDATE cumplimiento.operacion_evaluada_uif
                           SET estado = 'EVALUADA', evaluada_en = now(), tipo_cambio_aplicado = 0.14, monto_equivalente_usd = 14
                         WHERE transaccion_id = ?
                        """,
                        pendiente))
                .contains("R-UIF-22");
    }
}
