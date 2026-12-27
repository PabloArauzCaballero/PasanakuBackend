package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.aplicacion.ResueltoAFavor;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Los expedientes por atraso que se resolvieron a favor de la persona y todavia no se le avisaron a {@code aportes}. */
@Component
public class AtrasosDesestimadosRepositorio {

    public record SinAvisar(UUID expedienteId, boolean porDescargo) {}

    /** De a tandas por id: uno que falla no frena a los que siguen. */
    public List<SinAvisar> sinAvisar(DSLContext dsl, UUID despuesDe, int tanda) {
        return dsl.fetch(
                        """
                        SELECT * FROM (
                          SELECT r.id,
                                 EXISTS (SELECT 1 FROM garantia.descargo_participante d
                                          WHERE d.registro_id = r.id AND d.estado = 'ACEPTADO') AS por_descargo,
                                 EXISTS (SELECT 1 FROM garantia.sancion s
                                           JOIN garantia.apelacion_sancion a ON a.sancion_id = s.id
                                          WHERE s.registro_id = r.id AND a.estado = 'ACEPTADA') AS por_apelacion
                            FROM garantia.registro_incumplimiento r
                           WHERE r.tipo = ANY (?) AND r.obligacion_id IS NOT NULL AND r.id > ?
                             AND NOT EXISTS (SELECT 1 FROM garantia.evento_consumido m
                                              WHERE m.id_evento = r.id AND m.consumidor = ?)) x
                         WHERE por_descargo OR por_apelacion
                         ORDER BY id LIMIT ?
                        """,
                        DSL.val(ResueltoAFavor.POR_ATRASO.toArray(String[]::new)),
                        despuesDe,
                        ResueltoAFavor.MARCA,
                        tanda)
                .map(f -> new SinAvisar(f.get("id", UUID.class), f.get("por_descargo", Boolean.class)));
    }
}
