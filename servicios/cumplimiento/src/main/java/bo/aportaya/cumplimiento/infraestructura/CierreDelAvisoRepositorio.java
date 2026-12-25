package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.dominio.CierreDelAviso;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los pedidos de cierre del aviso y su rastro en la bitacora (R-SEG-21, regla 90.2.7). */
@Component
public class CierreDelAvisoRepositorio {

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /** Si ya hay un pedido sin resolver, la base lo rechaza. */
    public UUID pedir(
            DSLContext dsl, UUID incidenteId, ConteoDeAvisos conteo, String motivo, UUID quien, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.cierre_aviso_incidente
                    (id, incidente_seguridad_id, estado, declarados, afectados, avisados, sin_avisar, motivo, pedido_por, pedido_en)
                VALUES (?, ?, 'PEDIDO', ?, ?, ?, ?, ?, ?, ?::timestamptz)""",
                id,
                incidenteId,
                conteo.declarados(),
                conteo.afectados(),
                conteo.conAviso(),
                conteo.sinEntregar(),
                motivo,
                quien,
                ahora);
        return id;
    }

    /** El que espera a la otra persona, o el que cerro el aviso. */
    public Optional<CierreDelAviso> ultimo(DSLContext dsl, UUID incidenteId, String estado) {
        return dsl.fetchOptional(
                        """
                        SELECT id, declarados, afectados, avisados, sin_avisar, motivo, pedido_por, pedido_en
                          FROM cumplimiento.cierre_aviso_incidente
                         WHERE incidente_seguridad_id = ? AND estado = ?
                         ORDER BY pedido_en DESC, id LIMIT 1""",
                        incidenteId,
                        estado)
                .map(f -> new CierreDelAviso(
                        f.get("id", UUID.class),
                        f.get("declarados", Integer.class),
                        f.get("afectados", Integer.class),
                        f.get("avisados", Integer.class),
                        f.get("sin_avisar", Integer.class),
                        f.get("motivo", String.class),
                        f.get("pedido_por", UUID.class),
                        f.get("pedido_en", OffsetDateTime.class)));
    }

    /** {@code false} si otra persona ya lo resolvio: la precondicion va en la escritura. */
    public boolean resolver(DSLContext dsl, UUID cierreId, String estado, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.cierre_aviso_incidente SET estado = ?, resuelto_por = ?, resuelto_en = ?::timestamptz
                         WHERE id = ? AND estado = 'PEDIDO'""",
                        estado,
                        quien,
                        ahora,
                        cierreId)
                == 1;
    }

    /** Se cerro solo mientras el pedido esperaba: ya no hace falta que nadie lo confirme. */
    public void dejarSinEfecto(DSLContext dsl, UUID incidenteId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE cumplimiento.cierre_aviso_incidente SET estado = 'SIN_EFECTO', resuelto_en = ?::timestamptz
                 WHERE incidente_seguridad_id = ? AND estado = 'PEDIDO'""",
                ahora,
                incidenteId);
    }

    /** Quien lo pidio, confirmo, descarto, reestimo o reabrio, con los numeros de ese momento. Cantidades, nunca personas. */
    public void anotar(
            DSLContext dsl,
            UUID incidenteId,
            String accion,
            ConteoDeAvisos conteo,
            String motivo,
            Map<String, Object> antes,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        rastro(
                dsl,
                "incidente_seguridad",
                incidenteId,
                antes,
                Map.of(
                        "aviso", accion,
                        "declarados", conteo.declarados(),
                        "afectados", conteo.afectados(),
                        "avisados", conteo.conAviso(),
                        "sinAvisar", conteo.sinEntregar(),
                        "motivo", motivo),
                ctx,
                ahora);
    }

    /** El aviso por otro medio, por el identificador de la fila: ni la persona ni como se la contacto. */
    public void anotarOtroMedio(
            DSLContext dsl, UUID titularAfectadoId, AvisoPorOtroMedio aviso, ContextoSesion ctx, OffsetDateTime ahora) {
        rastro(
                dsl,
                "titular_afectado",
                titularAfectadoId,
                Map.of(),
                Map.of(
                        "aviso",
                        "POR_OTRO_MEDIO",
                        "medio",
                        aviso.medio(),
                        "cuando",
                        aviso.cuando().toString()),
                ctx,
                ahora);
    }

    private static void rastro(
            DSLContext dsl,
            String entidad,
            UUID entidadId,
            Map<String, Object> antes,
            Map<String, Object> despues,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id,
                     valor_anterior, valor_nuevo, motivo, fecha_hora)
                VALUES (?, ?, ?, 'CAMBIO_ESTADO', ?, ?, 'PANEL_ADMIN', ?, ?::jsonb, ?::jsonb,
                        'R-SEG-21: aviso a los afectados', ?::timestamptz)
                """,
                UUID.randomUUID(),
                entidad,
                entidadId,
                ctx.usuarioId(),
                ctx.rol(),
                BitacoraDeCribados.correlacion(ctx),
                antes.isEmpty() ? null : json(antes),
                json(despues),
                ahora);
    }

    private static String json(Map<String, Object> valores) {
        try {
            return JSON.writeValueAsString(valores);
        } catch (com.fasterxml.jackson.core.JsonProcessingException imposible) {
            throw new IllegalStateException("La bitacora no se puede escribir", imposible);
        }
    }
}
