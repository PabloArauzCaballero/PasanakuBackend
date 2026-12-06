package bo.aportaya.conversaciones.dominio.chat;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Una denuncia de un mensaje (CU-158). El detalle lo escribe quien denuncia: solo lo ve el moderador. */
public record DenunciaDelChat(
        UUID id,
        UUID mensajeId,
        UUID conversacionId,
        UUID denunciadaPor,
        String motivo,
        String detalle,
        String estado,
        OffsetDateTime creadaEn,
        OffsetDateTime resueltaEn) {}
