package bo.aportaya.nucleofinanciero;

import java.util.function.Supplier;
import org.jooq.DSLContext;

/** Las transferencias de antes de R-CTB-12 no tienen asiento y siguen en la base. Hoy no se puede escribir una asi. */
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
}
