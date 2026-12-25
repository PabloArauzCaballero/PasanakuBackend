package bo.aportaya.erp.infraestructura;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Quien vio o descargo un documento del ERP, en {@code comun.bitacora_evento} (regla 90.2.7). Va en la transaccion de la
 * lectura: sin rastro no hay lectura. Patron: {@code cumplimiento/.../BitacoraDeCribados}. Sin importes ni contenido.
 */
@Component
public class BitacoraDeAccesos {

    /** Lo que se miro, con el caso de uso que lo muestra. */
    public enum Entidad {
        ESTADO_FINANCIERO("estado_financiero_generado", "CU-106"),
        ARCHIVO_DE_FACTURA("archivo_de_factura", "CU-212"),
        TERCERO_YA_REGISTRADO("tercero_comercial", "CU-102: alta con un documento ya registrado");

        private final String tabla;
        private final String motivo;

        Entidad(String tabla, String motivo) {
            this.tabla = tabla;
            this.motivo = motivo;
        }
    }

    public enum Accion {
        ACCESO_DATOS,
        EXPORTACION
    }

    public void registrar(
            DSLContext dsl, Entidad entidad, UUID id, Accion accion, ContextoSesion ctx, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, motivo, fecha_hora)
                VALUES (?, ?, ?, ?, ?, ?, 'PANEL_ADMIN', ?, ?, ?::timestamptz)
                """,
                UUID.randomUUID(),
                entidad.tabla,
                id,
                accion.name(),
                ctx.usuarioId(),
                ctx.rol(),
                correlacion(ctx),
                entidad.motivo,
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
