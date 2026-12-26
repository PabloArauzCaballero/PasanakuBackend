package bo.aportaya.nucleofinanciero;

import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.DSLContext;

/** Las transferencias de antes de R-CTB-19 no tienen asiento y siguen en la base. Hoy no se puede escribir una asi. */
final class AntesDeLaRegla {

    private AntesDeLaRegla() {}

    /** Corre eso sin {@code ck_transferencia_con_asiento} y la repone igual que en el esquema. */
    static <T> T hacer(DSLContext duenio, Supplier<T> algo) {
        duenio.execute(
                "ALTER TABLE nucleo_financiero.transaccion_billetera DROP CONSTRAINT ck_transferencia_con_asiento");
        try {
            return algo.get();
        } finally {
            duenio.execute(
                    """
                    ALTER TABLE nucleo_financiero.transaccion_billetera ADD CONSTRAINT ck_transferencia_con_asiento
                      CHECK (tipo <> 'TRANSFERENCIA_P2P' OR asiento_contable_id IS NOT NULL) NOT VALID
                    """);
        }
    }

    /** Deja la transferencia (y su reverso) como las escribia la version anterior: movio la plata y el mayor no se entero. */
    static void quitarleElAsiento(DSLContext duenio, UUID t) {
        hacer(duenio, () -> {
            duenio.transaction(x -> {
                var d = x.dsl();
                d.execute("SET LOCAL session_replication_role = replica");
                d.execute(
                        "UPDATE nucleo_financiero.transaccion_billetera SET asiento_contable_id = NULL WHERE id = ? OR (tipo = 'REVERSO' AND origen_id = ?)",
                        t,
                        t);
                // Sin disparadores el saldo de las cuentas no se entera: se le devuelve lo que esas lineas le habian
                // sumado.
                d.execute(
                        """
                        UPDATE nucleo_financiero.cuenta_contable c SET saldo = c.saldo - l.sumado
                          FROM (SELECT m.cuenta_id, SUM(CASE k.naturaleza WHEN 'DEUDORA' THEN m.debe - m.haber ELSE m.haber - m.debe END) AS sumado
                                  FROM nucleo_financiero.movimiento_contable m
                                  JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                                  JOIN nucleo_financiero.cuenta_contable k ON k.id = m.cuenta_id
                                 WHERE a.origen_id = ? GROUP BY m.cuenta_id) l
                         WHERE c.id = l.cuenta_id
                        """,
                        t);
                d.execute(
                        "DELETE FROM nucleo_financiero.movimiento_contable m USING nucleo_financiero.asiento_contable a WHERE a.id = m.asiento_id AND a.origen_id = ?",
                        t);
                d.execute("DELETE FROM nucleo_financiero.asiento_contable WHERE origen_id = ?", t);
            });
            return null;
        });
    }
}
