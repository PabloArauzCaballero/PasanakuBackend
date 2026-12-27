package bo.aportaya.identidad.dominio.puertos;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Donde viven los codigos de segundo factor que salen del proceso (el del correo): compartidos por todas las replicas de
 * identidad y sobrevivientes a un reinicio (F1.L4.M16). Solo se guarda el hash con pepper, nunca el valor (regla 90.2.9);
 * un solo codigo vivo por persona; un solo uso, acierte o no; vence.
 */
public interface CodigosDeDesafio {

    /** Guarda el hash de {@code codigo} e invalida el anterior vivo de esa persona. Devuelve el id de la fila. */
    UUID guardar(UUID usuarioId, String codigo, Instant ahora, Duration vigencia);

    /** El proveedor del canal acepto el mensaje: el codigo queda marcado como entregado. */
    void marcarEntregado(UUID usuarioId, Instant ahora);

    /** El canal fallo: no queda un codigo vivo que nadie recibio. */
    void descartar(UUID usuarioId, Instant ahora);

    /** {@code true} si el ultimo codigo vivo de la persona salio por el canal y el proveedor lo acepto. */
    boolean entregado(UUID usuarioId, Instant ahora);

    /** Cuando salio el ultimo codigo de esa persona que no se uso bien: el vivo, el errado o el vencido. */
    Optional<Instant> ultimoSinUsar(UUID usuarioId);

    /**
     * Presenta un valor. El codigo vivo se consume en este intento (aciertes o no: reintentar sobre el mismo es lo que la
     * fuerza bruta necesita) y la comparacion es en tiempo constante. {@code false} si no hay codigo vivo o no coincide.
     */
    boolean consumir(UUID usuarioId, String presentado, Instant ahora);
}
