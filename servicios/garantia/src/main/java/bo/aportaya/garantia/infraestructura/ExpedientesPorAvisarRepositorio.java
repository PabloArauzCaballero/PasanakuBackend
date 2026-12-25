package bo.aportaya.garantia.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los expedientes de los que todavia falta avisar algo. Solo lectura: la marca vive en {@code garantia.evento_consumido}. */
@Component
public class ExpedientesPorAvisarRepositorio {

    /** De a {@code tanda} y en orden de identificador: quien llama sigue desde el ultimo hasta que no quede ninguno. */
    public List<UUID> sinMarca(DSLContext dsl, String marca, UUID despuesDe, int tanda) {
        return dsl.fetch(
                        """
                        SELECT r.id FROM garantia.registro_incumplimiento r
                         WHERE r.id > ?
                           AND NOT EXISTS (SELECT 1 FROM garantia.evento_consumido m
                                            WHERE m.id_evento = r.id AND m.consumidor = ?)
                         ORDER BY r.id
                         LIMIT ?
                        """,
                        despuesDe,
                        marca,
                        tanda)
                .map(f -> f.get(0, UUID.class));
    }
}
