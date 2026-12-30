package bo.aportaya.garantia.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los expedientes de cuota impaga de un grupo CON fondo vivo que todavia no tienen cobertura aplicada. Solo se cubre con
 * el fondo del mismo grupo del expediente. Que el expediente siga abierto lo decide la cobertura, con su candado.
 */
@Component
public class VencidasSinCubrirRepositorio {

    public record Candidata(
            UUID registroId, UUID grupoId, UUID obligacionId, UUID periodoId, UUID participanteId, UUID usuarioId) {}

    public List<Candidata> despuesDe(DSLContext dsl, UUID ultimoRegistro, int limite) {
        return dsl.fetch(
                        """
                        SELECT r.id, r.grupo_id, r.obligacion_id, r.periodo_id, r.participante_id, r.usuario_id
                          FROM garantia.registro_incumplimiento r
                          JOIN garantia.fondo_garantia f ON f.grupo_id = r.grupo_id AND f.estado = 'ACTIVO'
                         WHERE r.tipo IN ('APORTE_ATRASADO', 'APORTE_IMPAGO', 'APORTE_PARCIAL')
                           AND r.obligacion_id IS NOT NULL AND r.periodo_id IS NOT NULL AND r.id > ?::uuid
                           AND r.estado IN ('DETECTADO', 'NOTIFICADO', 'EN_GESTION_COBRANZA', 'CON_PROMESA_DE_PAGO')
                           AND NOT EXISTS (SELECT 1 FROM garantia.cobertura_incumplimiento c
                                            WHERE c.obligacion_id = r.obligacion_id AND c.estado = 'APLICADA')
                         ORDER BY r.id
                         LIMIT ?
                        """,
                        ultimoRegistro,
                        limite)
                .map(f -> new Candidata(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        f.get("obligacion_id", UUID.class),
                        f.get("periodo_id", UUID.class),
                        f.get("participante_id", UUID.class),
                        f.get("usuario_id", UUID.class)));
    }
}
