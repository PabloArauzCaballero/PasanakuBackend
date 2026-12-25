package bo.aportaya.garantia.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los expedientes de los que todavia falta avisar algo. Solo lectura: la marca vive en {@code garantia.evento_consumido}.
 *
 * <p>La marca lleva la fecha limite: un plazo que empieza de nuevo (R-GAR-22, o un aviso posterior) se vuelve a recordar.
 * Cuentan todas las constancias, asi que mientras el plazo esta frenado la marca no cambia. Las dos consultas la arman igual.
 */
@Component
public class ExpedientesPorAvisarRepositorio {

    /** La marca de ese aviso para el plazo que tiene hoy el expediente. */
    public String marcaDe(DSLContext dsl, UUID expedienteId, String marca) {
        return dsl.fetchOne(
                        """
                        SELECT ? || COALESCE((
                                 SELECT '.' || to_char(max(c.limite) AT TIME ZONE 'America/La_Paz', 'YYYYMMDD')
                                   FROM garantia.constancia_aviso_expediente c WHERE c.registro_id = ?), '')
                        """,
                        marca,
                        expedienteId)
                .get(0, String.class);
    }

    /** De a {@code tanda} y en orden de identificador: quien llama sigue desde el ultimo hasta que no quede ninguno. */
    public List<UUID> sinMarca(DSLContext dsl, String marca, UUID despuesDe, int tanda) {
        return dsl.fetch(
                        """
                        SELECT r.id FROM garantia.registro_incumplimiento r
                         WHERE r.id > ?
                           AND NOT EXISTS (
                                 SELECT 1 FROM garantia.evento_consumido m
                                  WHERE m.id_evento = r.id
                                    AND m.consumidor = ? || COALESCE((
                                          SELECT '.' || to_char(max(c.limite) AT TIME ZONE 'America/La_Paz', 'YYYYMMDD')
                                            FROM garantia.constancia_aviso_expediente c WHERE c.registro_id = r.id), ''))
                         ORDER BY r.id
                         LIMIT ?
                        """,
                        despuesDe,
                        marca,
                        tanda)
                .map(f -> f.get(0, UUID.class));
    }
}
