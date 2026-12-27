package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** Fixtura SINTETICA: saldo que entra por el libro (transaccion RECARGA cuadrada contra una puente de custodia). */
final class FixturaDelLibro {

    private FixturaDelLibro() {}

    static void acreditar(DSLContext dslFixtura, UUID cuentaId, BigDecimal monto, UUID politica) {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio
                    (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES (gen_random_uuid(), 'BOB', 'USD', (now() AT TIME ZONE 'America/La_Paz')::date, 6.96, 'MANUAL', now())
                ON CONFLICT DO NOTHING
                """);
        UUID puente = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'PUENTE_CUSTODIA', ?, 'BOB', 'ACTIVA', 'SIMPLIFICADA', 0, 0, true, now(), 0)
                """,
                puente,
                "PUE-" + SufijoUnico.nuevo(),
                politica);
        dslFixtura.transaction(config -> {
            var tx = DSL.using(config);
            UUID t = UUID.randomUUID();
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                         clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                    VALUES (?, 'RECARGA', 'APLICADA', 'BOB', ?, 'ORDEN_RECARGA', gen_random_uuid(), 'API',
                            ?, repeat('a', 64), now(), now())
                    """,
                    t,
                    monto,
                    "semilla-" + t);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 1, 'DEBITO', ?, 0, 0, 'Ingreso desde custodia', now())
                    """,
                    t,
                    puente,
                    monto);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 2, 'CREDITO', ?, ?, 0, 'Saldo de prueba', now())
                    """,
                    t,
                    cuentaId,
                    monto,
                    monto);
        });
    }
}
