package bo.aportaya.garantia.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Lo que {@code identidad} avisa al cambiar la cuenta de una persona. {@code eventoId} y {@code correlationId} son del mensaje. */
public record CambioDeAcceso(UUID eventoId, UUID correlationId, UUID usuarioId, Acceso acceso, OffsetDateTime desde) {

    public enum Acceso {
        COMPLETO,
        /** Cuenta suspendida: entra a defenderse y a pagar, asi que su plazo corre. */
        RESTRINGIDO,
        /** Bloqueada por seguridad: no entra de ninguna forma y no puede responder (R-GAR-22). */
        NINGUNO
    }
}
