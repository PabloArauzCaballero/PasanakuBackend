package bo.aportaya.notificaciones.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** L11 · What the four-eyes review of plantillas hands out: a proposal and the detail a reviewer reads. */
public final class RevisionDePlantilla {

    private RevisionDePlantilla() {}

    public record Propuesta(UUID plantillaId, UUID versionId, int version, String estadoRevision) {}

    public record Detalle(
            UUID plantillaId,
            String codigo,
            String canal,
            UUID versionId,
            int version,
            String idioma,
            String asunto,
            String cuerpo,
            String variablesJson,
            String estadoRevision,
            UUID propuestaPor,
            OffsetDateTime revisadaEn,
            String motivoRechazo) {}
}
