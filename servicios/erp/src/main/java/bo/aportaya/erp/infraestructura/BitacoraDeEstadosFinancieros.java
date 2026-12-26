package bo.aportaya.erp.infraestructura;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Quien vio o descargo un estado financiero, en {@code comun.bitacora_evento} (regla 90.2.7). Va en la transaccion de la
 * lectura: sin rastro no hay lectura. Patron: {@code cumplimiento/.../BitacoraDeCribados}. Sin importes ni contenido.
 */
@Component
public class BitacoraDeEstadosFinancieros {

    public enum Accion {
        ACCESO_DATOS,
        EXPORTACION
    }

    public void registrar(
            DSLContext dsl, UUID estadoFinancieroId, Accion accion, ContextoSesion ctx, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, motivo, fecha_hora)
                VALUES (?, 'estado_financiero_generado', ?, ?, ?, ?, 'PANEL_ADMIN', ?, 'CU-106', ?::timestamptz)
                """,
                UUID.randomUUID(),
                estadoFinancieroId,
                accion.name(),
                ctx.usuarioId(),
                ctx.rol(),
                correlacion(ctx),
                ahora);
    }

    /** La traza del pedido; si no es un UUID, uno derivado estable (la columna es UUID NOT NULL). */
    private static UUID correlacion(ContextoSesion ctx) {
        try {
            return UUID.fromString(ctx.traza().id());
        } catch (IllegalArgumentException noEsUuid) {
            return UUID.nameUUIDFromBytes(ctx.traza().id().getBytes(StandardCharsets.UTF_8));
        }
    }
}
