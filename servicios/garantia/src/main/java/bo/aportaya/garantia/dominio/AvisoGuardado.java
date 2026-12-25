package bo.aportaya.garantia.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que {@code notificaciones} confirma al guardar un aviso en la bandeja de la persona. {@code eventoId} y
 * {@code correlationId} son del mensaje; {@code expedienteId} es el {@code referenciaId} del pacto; {@code fechaLimite}, la fecha que se le mostro a la persona.
 */
public record AvisoGuardado(
        UUID eventoId,
        UUID correlationId,
        Tipo tipo,
        UUID expedienteId,
        UUID usuarioId,
        OffsetDateTime guardadoEn,
        Optional<OffsetDateTime> fechaLimite) {

    /** Los avisos que hacen correr un plazo del expediente (R-GAR-21). */
    public enum Tipo {
        /** Se le conto que se abrio el expediente: desde aca corre el plazo de descargo. */
        DESCARGO_HABILITADO,
        /** Se le conto que su descargo se rechazo: desde aca corre el plazo de apelacion. */
        DESCARGO_RESUELTO,
        /** Se le conto que su apelacion se rechazo. No abre plazo: solo hace falta si se rechazo con el plazo frenado (R-GAR-22). */
        APELACION_RESUELTA
    }
}
