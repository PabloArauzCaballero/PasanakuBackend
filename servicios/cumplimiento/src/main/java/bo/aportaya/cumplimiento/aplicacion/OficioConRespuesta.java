package bo.aportaya.cumplimiento.aplicacion;

import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-45 · lo que ve quien aprueba: el oficio y la respuesta que otra persona dejo preparada. */
public record OficioConRespuesta(
        UUID id,
        String autoridad,
        String numeroOficio,
        OffsetDateTime plazoRespuesta,
        String alcance,
        String documentoUrl,
        String respuestaUrl,
        String hashRespuesta,
        UUID preparadaPor,
        OffsetDateTime preparadaEn) {}
