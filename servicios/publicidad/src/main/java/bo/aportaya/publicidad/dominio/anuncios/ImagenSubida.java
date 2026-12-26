package bo.aportaya.publicidad.dominio.anuncios;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Una imagen con el resultado de su revision. */
public record ImagenSubida(
        UUID id,
        String titulo,
        Optional<String> texto,
        String estado,
        Optional<String> motivo,
        OffsetDateTime creadaEn) {}
