package bo.aportaya.notificaciones.dominio.campanas;

import java.time.OffsetDateTime;

/** Lo que escribe quien arma la campana. */
public record Contenido(
        String nombre, TextoDeCampana texto, String publico, String objetivo, OffsetDateTime programadaPara) {}
