package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.DestinatariosDeAvisos;
import bo.aportaya.grupos.dominio.DestinatariosDeAvisos.Integrante;
import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** A quien avisar de un hecho de un grupo: solo identificadores, nombre del grupo y turnos. Nunca telefono ni correo. */
public final class DestinatariosDeAvisosRepositorio {

    private DestinatariosDeAvisosRepositorio() {}

    /**
     * Un integrante por participante vinculado que tiene cupo, aunque tenga varios cupos: sale el primero de sus turnos.
     *
     * @param zona la zona en que se lee la fecha del sorteo
     * @return vacio si el grupo no existe
     */
    public static Optional<DestinatariosDeAvisos> de(DSLContext dsl, UUID grupoId, String zona) {
        var grupo = dsl.fetchOptional(
                """
                SELECT g.nombre, g.cupos_totales, g.estado = 'CANCELADO' AS cancelado,
                       (SELECT (coalesce(s.fecha_revelado_prevista, s.fecha_ejecucion) AT TIME ZONE ?)::date
                          FROM grupos.sorteo_turnos s
                         WHERE s.grupo_id = g.id AND s.estado <> 'ANULADO'
                         ORDER BY s.fecha_compromiso DESC LIMIT 1) AS fecha_sorteo
                  FROM grupos.grupo g
                 WHERE g.id = ?
                """,
                zona,
                grupoId);
        return grupo.map(g -> new DestinatariosDeAvisos(
                grupoId,
                g.get("nombre", String.class),
                g.get("cupos_totales", Integer.class),
                g.get("fecha_sorteo", LocalDate.class),
                dsl.fetch(
                                """
                                SELECT DISTINCT ON (p.id) p.id, p.usuario_id, t.orden_asignado, pe.fecha_entrega_prevista
                                  FROM grupos.cupo c
                                  JOIN grupos.participante p ON p.id = c.participante_id
                                  LEFT JOIN grupos.turno t ON t.cupo_id = c.id AND t.estado <> 'ANULADO'
                                  LEFT JOIN grupos.periodo pe ON pe.id = t.periodo_id
                                 WHERE c.grupo_id = ? AND p.estado = ANY (?)
                                 ORDER BY p.id, t.orden_asignado NULLS LAST
                                """,
                                grupoId,
                                EstadoDeParticipante.VINCULADOS.stream()
                                        .map(Enum::name)
                                        .toArray(String[]::new))
                        .map(f -> new Integrante(
                                f.get("id", UUID.class),
                                f.get("usuario_id", UUID.class),
                                f.get("orden_asignado", Integer.class),
                                f.get("fecha_entrega_prevista", LocalDate.class))),
                g.get("cancelado", Boolean.class)));
    }
}
