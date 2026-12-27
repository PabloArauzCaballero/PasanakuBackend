package bo.aportaya.publicidad.enlaces.dominio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Una pagina de enlaces: el borrador que se edita y lo que ya se publico o espera (CU-186). */
public record PaginaDeEnlaces(
        UUID id,
        String codigo,
        String nombre,
        List<Bloque> borrador,
        int version,
        UUID publicadaId,
        UUID creadoPor,
        OffsetDateTime creadoEn,
        OffsetDateTime actualizadoEn,
        Optional<VersionDePagina> publicada,
        Optional<VersionDePagina> pendiente) {}
