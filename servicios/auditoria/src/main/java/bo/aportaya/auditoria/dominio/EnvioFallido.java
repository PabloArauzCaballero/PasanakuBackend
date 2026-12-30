package bo.aportaya.auditoria.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Un aviso del outbox de un servicio que no salio, sin su contenido. */
public record EnvioFallido(
        String servicio,
        UUID eventoId,
        String tipo,
        boolean agotado,
        int intentos,
        OffsetDateTime ocurridoEn,
        OffsetDateTime proximoIntentoEn,
        String motivo) {}
