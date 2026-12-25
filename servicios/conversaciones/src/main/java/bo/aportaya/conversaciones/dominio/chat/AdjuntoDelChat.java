package bo.aportaya.conversaciones.dominio.chat;

import java.util.UUID;

/** Un adjunto del chat (ADR-034): la clave del objeto es opaca y nunca sale hacia el cliente ni a un log. */
public record AdjuntoDelChat(
        UUID id,
        UUID conversacionId,
        UUID mensajeId,
        UUID subidoPor,
        String claveObjeto,
        String tipoDetectado,
        long bytes,
        Integer duracionMs,
        Integer ancho,
        Integer alto,
        String estado) {}
