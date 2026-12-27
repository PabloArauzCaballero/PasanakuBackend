package bo.aportaya.notificaciones.dominio;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-184 · un aviso en la bandeja de la persona. */
public record AvisoRecibido(
        UUID id,
        boolean comercial,
        String titulo,
        String detalle,
        Optional<String> ruta,
        boolean leido,
        OffsetDateTime recibidoEn) {}
