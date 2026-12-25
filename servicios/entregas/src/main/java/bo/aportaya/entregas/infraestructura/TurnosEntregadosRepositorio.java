package bo.aportaya.entregas.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Las entregas hechas de las que nunca salio el aviso del turno: lo que falta completar. */
@Component
public class TurnosEntregadosRepositorio {

    /** De que turno es una entrega y que participante la cobro: identificadores, sin importes. */
    public record Entregado(UUID entregaId, UUID grupoId, UUID periodoId, UUID turnoId, UUID participanteId) {}

    /** De la mas vieja a la mas nueva y bloqueadas: otra replica toma las siguientes. */
    public List<Entregado> sinAviso(DSLContext dsl, String tipo, int limite) {
        return dsl.fetch(
                        """
                        SELECT e.id, e.grupo_id, e.periodo_id, e.turno_id, e.beneficiario_participante_id
                          FROM entregas.entrega_fondo e
                         WHERE e.estado = 'ENTREGADA'
                           AND NOT EXISTS (SELECT 1 FROM entregas.evento_dominio ev
                                            WHERE ev.agregado_id = e.id AND ev.tipo = ?)
                         ORDER BY e.fecha_entrega, e.id
                         LIMIT ?
                         FOR UPDATE OF e SKIP LOCKED
                        """,
                        tipo,
                        limite)
                .map(f -> new Entregado(
                        f.get(0, UUID.class),
                        f.get(1, UUID.class),
                        f.get(2, UUID.class),
                        f.get(3, UUID.class),
                        f.get(4, UUID.class)));
    }
}
