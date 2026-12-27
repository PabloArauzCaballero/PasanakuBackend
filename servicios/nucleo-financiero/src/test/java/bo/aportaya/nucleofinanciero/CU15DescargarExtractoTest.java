package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 · El archivo del extracto: que cierre, que no corte y que diga la verdad en los bordes. */
class CU15DescargarExtractoTest extends BaseDeExtracto {

    private static LocalDate hoy() {
        return Reloj.delSistema().hoy();
    }

    @Test
    @DisplayName("cuadre: saldo inicial, cada movimiento con su saldo, totales y saldo final cierran al centavo")
    void cierra() {
        var p = persona();
        entra(p.cuenta(), "100.10", enLaPaz("2026-10-31T12:00:00"));
        entra(p.cuenta(), "50.05", enLaPaz("2026-11-03T09:15:00"));
        sale(p.cuenta(), "30.00", enLaPaz("2026-11-20T18:40:00"));
        entra(p.cuenta(), "7.00", enLaPaz("2026-12-01T08:00:00"));

        var csv = renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV));

        assertThat(csv).contains("01/11/2026;Saldo inicial;;;;100,10", "Período;del 01/11/2026 al 30/11/2026");
        assertThat(csv).anyMatch(r -> r.matches("03/11/2026 09:15;Depósito a tu cuenta;[0-9A-F-]{13};;50,05;150,15"));
        assertThat(csv).anyMatch(r -> r.matches("20/11/2026 18:40;Retiro a tu banco;[0-9A-F-]{13};30,00;;120,15"));
        assertThat(csv).contains("Total de débitos;30,00", "Total de créditos;50,05", "Saldo final;120,15");
        assertThat(csv).noneMatch(r -> r.startsWith("01/12/2026") || r.startsWith("31/10/2026"));
    }

    @Test
    @DisplayName("cuadre: un pago de las 23:59 de La Paz es de ese dia, y el de las 00:00 es del siguiente")
    void cambioDeDia() {
        var p = persona();
        entra(p.cuenta(), "1.00", enLaPaz("2026-11-30T23:59:59"));
        entra(p.cuenta(), "2.00", enLaPaz("2026-12-01T00:00:00"));

        assertThat(renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV)))
                .contains("Saldo final;1,00")
                .noneMatch(r -> r.startsWith("01/12/2026"));
        assertThat(renglones(bajar(p, "2026-12-01", "2026-12-01", Formato.CSV)))
                .contains("01/12/2026;Saldo inicial;;;;1,00", "Saldo final;3,00")
                .noneMatch(r -> r.startsWith("30/11/2026"));
    }

    @Test
    @DisplayName("cuadre: un mes sin movimientos sale igual, con el saldo que venia")
    void mesVacio() {
        var p = persona();
        entra(p.cuenta(), "80.00", enLaPaz("2026-09-10T10:00:00"));

        assertThat(renglones(bajar(p, "2026-10-01", "2026-10-31", Formato.CSV)))
                .contains(
                        "01/10/2026;Saldo inicial;;;;80,00",
                        "Movimientos;no hubo en este período.",
                        "Saldo final;80,00");
    }

    @Test
    @DisplayName("cuadre: lo retenido sigue siendo parte del saldo, y el pie dice cuanto es y cierra con la app")
    void retenido() {
        var p = persona();
        entra(p.cuenta(), "200.00", enLaPaz("2026-11-10T10:00:00"));
        dueno.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo (id, cuenta_billetera_id, motivo, monto, estado, expira_en, creada_en)
                VALUES (gen_random_uuid(), ?, 'DISPUTA', 50.00, 'VIGENTE', now() + interval '1 day', now())
                """,
                p.cuenta());

        assertThat(renglones(bajar(p, "2026-11-01", hoy().toString(), Formato.CSV)))
                .contains(
                        "Saldo final;200,00",
                        "Retenido dentro del saldo final;50,00",
                        "Disponible dentro del saldo final;150,00");
        assertThat(renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV)))
                .as("de un mes pasado no se sabe cuanto estaba retenido: no se dice")
                .contains("Saldo final;200,00")
                .noneMatch(r -> r.contains("Retenido"));
    }

    @Test
    @DisplayName("cuadre: con plata retenida por orden de autoridad dice cuanto, y nunca por que")
    void retenidoPorAutoridad() {
        var p = persona();
        entra(p.cuenta(), "200.00", enLaPaz("2026-11-10T10:00:00"));
        dueno.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo (id, cuenta_billetera_id, motivo, monto, estado, creada_en)
                VALUES (gen_random_uuid(), ?, 'ORDEN_AUTORIDAD', 80.00, 'VIGENTE', now())
                """,
                p.cuenta());

        var texto = String.join("\n", renglones(bajar(p, "2026-11-01", hoy().toString(), Formato.CSV)))
                .toLowerCase(java.util.Locale.ROOT);
        assertThat(texto).contains("retenido dentro del saldo final;80,00");
        assertThat(texto)
                .doesNotContain("autoridad")
                .doesNotContain("bloque")
                .doesNotContain("cumplimiento")
                .doesNotContain("suspen");
    }

    @Test
    @DisplayName("cuadre: una recarga de prueba sale marcada y con su aviso; una comun, no")
    void simulados() {
        var p = persona();
        entra(p.cuenta(), "10.00", enLaPaz("2026-11-05T10:00:00"));
        assertThat(renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV)))
                .noneMatch(r -> r.toLowerCase(java.util.Locale.ROOT).contains("simulado"));

        UUID orden = UUID.randomUUID();
        dueno.execute(
                """
                INSERT INTO nucleo_financiero.orden_recarga
                    (id, cuenta_billetera_id, monto_bruto, monto_acreditado, moneda, estado, clave_idempotencia,
                     qr_contenido, qr_origen)
                VALUES (?, ?, 25, 25, 'BOB', 'ACREDITADA', ?, 'PASANAKU-PRUEBA', 'PRUEBA')
                """,
                orden,
                p.cuenta(),
                "extracto-" + orden);
        UUID recarga = mover(
                p.cuenta(),
                "RECARGA",
                "ORDEN_RECARGA",
                orden,
                true,
                "25.00",
                "Recarga acreditada",
                enLaPaz("2026-11-06T10:00:00"));
        mover(
                p.cuenta(),
                "REVERSO",
                "AJUSTE",
                recarga,
                false,
                "25.00",
                "Reverso de: Recarga acreditada",
                enLaPaz("2026-11-07T10:00:00"));

        assertThat(renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV)))
                .anyMatch(r -> r.startsWith("06/11/2026 10:00;[SIMULADO] Depósito a tu cuenta;"))
                .anyMatch(r -> r.startsWith("07/11/2026 10:00;[SIMULADO] Corrección de una operación anterior;"))
                .anyMatch(r -> r.startsWith("05/11/2026 10:00;Depósito a tu cuenta;"))
                .anyMatch(r -> r.startsWith("Aviso;"));
    }

    @Test
    @DisplayName("rechaza ejecutar como formula el concepto que escribio otra persona, que igual llega entero")
    void conceptoHostil() {
        var p = persona();
        String formula = "=HYPERLINK(\"http://malo.example\";\"cobrar\")";
        mover(
                p.cuenta(),
                "TRANSFERENCIA_P2P",
                "TRANSFERENCIA_P2P",
                UUID.randomUUID(),
                true,
                "5.00",
                formula,
                enLaPaz("2026-11-07T10:00:00"));
        String largo = "ñ".repeat(160);
        mover(
                p.cuenta(),
                "TRANSFERENCIA_P2P",
                "TRANSFERENCIA_P2P",
                UUID.randomUUID(),
                false,
                "1.00",
                largo,
                enLaPaz("2026-11-08T10:00:00"));

        String csv =
                new String(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV).contenido(), StandardCharsets.UTF_8);
        assertThat(csv).contains("'=HYPERLINK").doesNotContain(": =HYPERLINK").contains(largo);
        assertThat(bajar(p, "2026-11-01", "2026-11-30", Formato.PDF).contenido())
                .isNotEmpty();
    }

    @Test
    @DisplayName(
            "rechaza el PDF en el que no entran cinco mil movimientos, sin cortarlo; la planilla sale completa y cierra")
    void miles() {
        var p = persona();
        entra(p.cuenta(), "5000.00", enLaPaz("2026-11-01T00:00:00"));
        // Sin disparadores: recalculan el saldo en cada fila y cinco mil tardan minutos. La suma da cero, no lo cambia.
        dueno.transaction(c -> {
            var tx = org.jooq.impl.DSL.using(c);
            tx.execute("SET LOCAL session_replication_role = replica");
            tx.execute(
                    """
                WITH t AS (
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                         clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                    VALUES (gen_random_uuid(), 'AJUSTE_OPERATIVO', 'APLICADA', 'BOB', 5000, 'AJUSTE', gen_random_uuid(),
                            'BATCH', gen_random_uuid()::text, repeat('a', 64), '2026-11-02', '2026-11-02')
                    RETURNING id)
                INSERT INTO nucleo_financiero.movimiento_billetera
                    (transaccion_id, cuenta_billetera_id, orden, sentido, monto, glosa, registrado_en)
                SELECT t.id, ?, 1 + i % 2, CASE WHEN i % 2 = 0 THEN 'DEBITO' ELSE 'CREDITO' END, 1.01, 'ajuste',
                       timestamptz '2026-11-02 12:00-04' + i * interval '1 second'
                  FROM t, generate_series(1, 5000) AS i
                """,
                    p.cuenta());
        });

        var csv = renglones(bajar(p, "2026-11-01", "2026-11-30", Formato.CSV));
        assertThat(csv.stream().filter(r -> r.startsWith("02/11/2026")).count()).isEqualTo(5000);
        assertThat(csv).contains("Total de débitos;2525,00", "Total de créditos;7525,00", "Saldo final;5000,00");

        assertThatThrownBy(() -> bajar(p, "2026-11-01", "2026-11-30", Formato.PDF))
                .hasMessageContaining("por mes")
                .hasMessageContaining("CSV");
    }

    @Test
    @DisplayName(
            "cuadre: la constancia guarda la huella exacta del archivo y no el codigo; cada descarga tiene la suya")
    void constancia() throws Exception {
        var p = persona();
        entra(p.cuenta(), "12.34", enLaPaz("2026-11-05T10:00:00"));

        var pdf = bajar(p, "2026-11-01", "2026-11-30", Formato.PDF);
        var csv = bajar(p, "2026-11-01", "2026-11-30", Formato.CSV);

        assertThat(new String(pdf.contenido(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.nombre()).isEqualTo("extracto-aportaya-2026-11-01-a-2026-11-30.pdf");
        var fila = dueno.fetchOne(
                """
                SELECT * FROM nucleo_financiero.estado_cuenta_billetera WHERE cuenta_billetera_id = ? AND formato = 'CSV'
                """,
                p.cuenta());
        assertThat(fila.get("hash_archivo", String.class))
                .isEqualTo(HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(csv.contenido())));
        assertThat(fila.get("saldo_final", BigDecimal.class)).isEqualByComparingTo("12.34");
        assertThat(fila.get("solicitado_por", UUID.class)).isEqualTo(p.id());
        assertThat(fila.get("motivo_tercero")).isNull();
        // El nombre va en el archivo y no en la constancia, que no se puede borrar.
        assertThat(fila.toString()).doesNotContain(TITULAR);
        assertThat(renglones(csv)).contains("Titular;" + TITULAR);
        assertThat(fila.toString()).doesNotContain(codigoDe(csv));
        assertThat(contar(
                        """
                        SELECT count(DISTINCT huella_codigo) FROM nucleo_financiero.estado_cuenta_billetera
                         WHERE cuenta_billetera_id = ?
                        """,
                        p.cuenta()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("rechaza un rango al reves, a futuro o de mas de un año; un año exacto entra")
    void rangos() {
        var p = persona();
        for (String[] malo : new String[][] {
            {"2026-11-02", "2026-11-01"},
            {"2026-11-01", hoy().plusDays(1).toString()},
            {hoy().minusDays(366).toString(), hoy().toString()}
        }) {
            assertThatThrownBy(() -> bajar(p, malo[0], malo[1], Formato.CSV))
                    .extracting("codigo.valor")
                    .isEqualTo("AP-CU15-04");
        }
        assertThat(bajar(p, hoy().minusDays(365).toString(), hoy().toString(), Formato.CSV)
                        .contenido())
                .isNotEmpty();
    }
}
