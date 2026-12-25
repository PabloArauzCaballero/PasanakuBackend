package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Un evento del feed de una conversacion, listo para salir por el socket o por {@code listarEventosDeConversacion}.
 * {@code mensaje} es el esquema {@code Mensaje} del contrato REST (solo en {@code MENSAJE_NUEVO}); {@code datos}, los
 * identificadores y estados del cambio. {@code clienteId} y {@code socioId} dicen a que sockets va.
 */
public record EventoEnVivo(
        UUID conversacionId,
        long version,
        String tipoEvento,
        UUID mensajeId,
        Map<String, Object> mensaje,
        Map<String, Object> datos,
        OffsetDateTime ocurridoEn,
        UUID clienteId,
        UUID socioId) {

    public EventoEnVivo {
        Objects.requireNonNull(conversacionId, "conversacionId");
        Objects.requireNonNull(tipoEvento, "tipoEvento");
        datos = datos == null ? Map.of() : Map.copyOf(datos);
    }

    /** {@code carpetaId} viaja solo hacia el lado del socio (tiempo-real-v1.md, CONVERSACION_ACTUALIZADA). */
    public Map<String, Object> datosPara(boolean ladoSocio) {
        if (ladoSocio || !datos.containsKey("carpetaId")) {
            return datos;
        }
        var sinCarpeta = new java.util.HashMap<>(datos);
        sinCarpeta.remove("carpetaId");
        return Map.copyOf(sinCarpeta);
    }
}
