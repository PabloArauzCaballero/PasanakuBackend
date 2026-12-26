package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Hecha;
import bo.aportaya.cumplimiento.dominio.RevisionDeConocimiento.Resultado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-06 · la revision de conocimiento que hace una persona (R-UIF-25), en {@code revision_periodica_kyc}. */
@Component
public class RevisionDeConocimientoRepositorio {

    public Optional<UUID> deQuienEs(DSLContext dsl, UUID calificacionId) {
        return dsl.fetchOptional(
                        "SELECT usuario_id FROM cumplimiento.calificacion_riesgo_cliente WHERE id = ?", calificacionId)
                .map(f -> f.get("usuario_id", UUID.class));
    }

    /** La fecha sale de la misma cuenta que {@code fn_plazos_de_cumplimiento}: la ultima hecha mas la periodicidad. */
    public Optional<RevisionDeConocimiento> vigente(DSLContext dsl, UUID calificacionId, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        SELECT x.*, ((x.vence_el + 1)::timestamp AT TIME ZONE 'America/La_Paz')
                                      <= ?::timestamptz + make_interval(days => x.dias_de_aviso) AS pendiente
                          FROM (SELECT c.id, c.usuario_id, c.nivel, c.periodicidad_revision_meses AS meses, z.dias_de_aviso,
                                       GREATEST(c.proxima_revision,
                                                (h.fecha_ejecutada + make_interval(months => c.periodicidad_revision_meses))::date)
                                         AS vence_el,
                                       h.id AS hecha_id, h.resultado, h.ejecutada_por, h.fecha_ejecutada, h.fundamento, h.respaldo
                                  FROM cumplimiento.calificacion_riesgo_cliente c
                                  JOIN cumplimiento.plazo_de_cumplimiento z ON z.tipo = 'REVISION_CONOCIMIENTO'
                                  LEFT JOIN LATERAL (
                                       SELECT r.* FROM cumplimiento.revision_periodica_kyc r
                                        WHERE r.usuario_id = c.usuario_id AND r.estado = 'EJECUTADA'
                                        ORDER BY r.fecha_ejecutada DESC, r.registrada_en DESC NULLS LAST, r.id LIMIT 1) h ON true
                                 WHERE c.id = ? AND c.vigente_hasta IS NULL) x
                        """,
                        ahora,
                        calificacionId)
                .map(f -> new RevisionDeConocimiento(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("nivel", String.class),
                        f.get("meses", Integer.class),
                        f.get("vence_el", LocalDate.class),
                        f.get("pendiente", Boolean.class),
                        Optional.ofNullable(f.get("hecha_id", UUID.class))
                                .map(id -> new Hecha(
                                        id,
                                        f.get("resultado", String.class),
                                        f.get("ejecutada_por", UUID.class),
                                        f.get("fecha_ejecutada", LocalDate.class),
                                        f.get("fundamento", String.class),
                                        f.get("respaldo", String.class)))));
    }

    /** Completa la que ya estaba programada para esa fecha o, si nadie la programo, la crea hecha. */
    public UUID registrar(
            DSLContext dsl,
            RevisionDeConocimiento revision,
            UUID ejecutadaPor,
            Resultado resultado,
            String fundamento,
            String respaldo,
            LocalDate hoy,
            OffsetDateTime ahora) {
        var completada = dsl.fetchOptional(
                """
                UPDATE cumplimiento.revision_periodica_kyc
                   SET estado = 'EJECUTADA', calificacion_riesgo_id = ?, ejecutada_por = ?, resultado = ?, fundamento = ?,
                       respaldo = ?, fecha_ejecutada = ?::date, registrada_en = ?::timestamptz
                 WHERE id = (SELECT id FROM cumplimiento.revision_periodica_kyc
                              WHERE usuario_id = ? AND fecha_programada = ?::date AND estado <> 'EJECUTADA'
                              ORDER BY id LIMIT 1)
                RETURNING id
                """,
                revision.calificacionId(),
                ejecutadaPor,
                resultado.name(),
                fundamento,
                respaldo,
                hoy,
                ahora,
                revision.usuarioId(),
                revision.venceEl());
        return completada
                .orElseGet(() -> dsl.fetchSingle(
                        """
                        INSERT INTO cumplimiento.revision_periodica_kyc
                            (calificacion_riesgo_id, ejecutada_por, resultado, fundamento, respaldo, fecha_ejecutada, registrada_en,
                             usuario_id, fecha_programada, estado)
                        VALUES (?, ?, ?, ?, ?, ?::date, ?::timestamptz, ?, ?::date, 'EJECUTADA')
                        RETURNING id
                        """,
                        revision.calificacionId(),
                        ejecutadaPor,
                        resultado.name(),
                        fundamento,
                        respaldo,
                        hoy,
                        ahora,
                        revision.usuarioId(),
                        revision.venceEl()))
                .get("id", UUID.class);
    }

    /** Regla 90.2.7: quien miro el riesgo de una persona, sin decir cual es. */
    public void anotarLectura(DSLContext dsl, UUID calificacionId, ContextoSesion ctx) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, motivo, fecha_hora)
                VALUES (gen_random_uuid(), 'calificacion_riesgo_cliente', ?, 'ACCESO_DATOS', ?, ?, 'PANEL_ADMIN', ?,
                        'consultarRevisionDeConocimiento', now())
                """,
                calificacionId,
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()));
    }
}
