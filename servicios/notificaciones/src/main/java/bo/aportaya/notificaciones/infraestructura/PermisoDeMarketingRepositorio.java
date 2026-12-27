package bo.aportaya.notificaciones.infraestructura;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code permiso_marketing}: la copia local de lo ultimo que dijo cada persona. Lleva politica de fila: se usa como sistema. */
@Component
public class PermisoDeMarketingRepositorio {

    /** El consentimiento que publica identidad. Un evento viejo que llega tarde no pisa la decision mas nueva. */
    public boolean aplicar(
            DSLContext dsl, UUID usuarioId, String canal, boolean otorgado, String version, OffsetDateTime ocurridoEn) {
        return dsl.execute(
                        """
                        INSERT INTO notificaciones.permiso_marketing
                            (id, usuario_id, canal, otorgado, version_texto, ocurrido_en)
                        VALUES (gen_random_uuid(), ?, ?, ?, ?, ?::timestamptz)
                        ON CONFLICT (canal, usuario_id) DO UPDATE
                           SET otorgado = EXCLUDED.otorgado, version_texto = EXCLUDED.version_texto,
                               ocurrido_en = EXCLUDED.ocurrido_en
                         WHERE permiso_marketing.ocurrido_en < EXCLUDED.ocurrido_en
                            -- Dos decisiones con la misma hora: gana el retiro.
                            OR (permiso_marketing.ocurrido_en = EXCLUDED.ocurrido_en AND NOT EXCLUDED.otorgado)
                        """,
                        usuarioId,
                        canal,
                        otorgado,
                        version,
                        ocurridoEn)
                == 1;
    }
}
