package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * La politica de mora propia de un grupo (R-GRP-24): la general, con el tope que el grupo fijo en su moneda. Los dias y la
 * tasa son los de la general en ese momento; un grupo no elige la tasa.
 */
public class PoliticaDelGrupoRepositorio {

    /** Una sola por grupo ({@code uq_politica_mora_grupo}): repetir el inicio no cambia la que ya esta. */
    public void fijarTope(DSLContext dsl, UUID grupoId, Dinero tope) {
        dsl.execute(
                """
                INSERT INTO aportes.politica_mora
                    (id, grupo_id, dias_gracia, tipo_recargo, valor_recargo, tope_recargo,
                     dias_para_mora_grave, dias_para_incumplimiento, aplica_automatico, vigente_desde)
                SELECT gen_random_uuid(), ?, dias_gracia, tipo_recargo, valor_recargo, ?,
                       dias_para_mora_grave, dias_para_incumplimiento, aplica_automatico, now()
                  FROM aportes.politica_mora
                 WHERE grupo_id IS NULL
                 ORDER BY vigente_desde DESC
                 LIMIT 1
                ON CONFLICT DO NOTHING
                """,
                grupoId,
                tope.monto());
        if (!dsl.fetchExists(
                dsl.selectOne().from("aportes.politica_mora").where("grupo_id = ?", grupoId))) {
            throw new IllegalStateException("No hay politica de mora general: el tope del grupo no se puede fijar");
        }
    }
}
