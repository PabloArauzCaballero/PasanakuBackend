package bo.aportaya.aportes.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** R-GRP-26 · lo que identidad avisa de una cuenta: desde cuando entra completa, restringida o nada. */
public record CambioDeAcceso(UUID eventoId, UUID correlationId, UUID usuarioId, Acceso acceso, OffsetDateTime desde) {

    public enum Acceso {
        COMPLETO,
        RESTRINGIDO,
        NINGUNO
    }
}
