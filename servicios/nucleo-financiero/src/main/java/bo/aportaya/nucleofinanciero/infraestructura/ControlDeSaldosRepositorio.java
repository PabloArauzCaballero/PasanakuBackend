package bo.aportaya.nucleofinanciero.infraestructura;

import java.time.OffsetDateTime;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code control_saldo_contable}: la constancia de cada comparacion entre el saldo guardado y el mayor (R-CTB-22). */
@Component
public class ControlDeSaldosRepositorio {

    /** Alcanza para empezar a buscar la causa; el resto lo da {@code fn_ctb_saldos_distintos()}. */
    private static final int CUENTAS_EN_EL_DETALLE = 100;

    /**
     * Compara todas las cuentas y deja la constancia, en UNA sentencia: es una sola foto de la base, asi que un asiento que se
     * esta escribiendo no se ve ni en el saldo ni en sus lineas, y no da una falsa alarma.
     */
    public Resultado comparar(DSLContext dsl, OffsetDateTime ahora) {
        return dsl.fetchOne(
                        """
                        WITH distintas AS MATERIALIZED (SELECT * FROM aportes.fn_ctb_saldos_distintos())
                        INSERT INTO nucleo_financiero.control_saldo_contable
                            (corrido_en, cuentas_revisadas, cuentas_distintas, detalle)
                        SELECT CAST(? AS timestamptz),
                               (SELECT count(*) FROM nucleo_financiero.cuenta_contable),
                               (SELECT count(*) FROM distintas),
                               COALESCE((SELECT jsonb_agg(jsonb_build_object('cuentaId', d.cuenta_id,
                                                                             'guardado', d.guardado::text,
                                                                             'segunElMayor', d.segun_el_mayor::text))
                                           FROM (SELECT * FROM distintas ORDER BY cuenta_id LIMIT ?) d), '[]'::jsonb)
                        RETURNING cuentas_revisadas, cuentas_distintas
                        """,
                        ahora,
                        CUENTAS_EN_EL_DETALLE)
                .map(f -> new Resultado(f.get(0, Integer.class), f.get(1, Integer.class)));
    }

    public record Resultado(int revisadas, int distintas) {}
}
