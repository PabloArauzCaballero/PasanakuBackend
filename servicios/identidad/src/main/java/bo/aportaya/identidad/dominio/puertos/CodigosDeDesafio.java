package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Donde viven los codigos de segundo factor que salen del proceso (el del correo): compartidos por todas las replicas de
 * identidad y sobrevivientes a un reinicio (F1.L4.M16). Solo se guarda el hash con pepper, nunca el valor (regla 90.2.9);
 * un solo codigo vivo por persona para entrar y otro para confirmar, que vale solo para la operacion con que se guardo; un solo uso, acierte o no; vence.
 */
public interface CodigosDeDesafio {

    /** Guarda el hash de {@code codigo} e invalida el anterior vivo de esa persona para lo mismo (entrar o confirmar). Devuelve el id de la fila. */
    UUID guardar(UUID usuarioId, OperacionAConfirmar operacion, String codigo, Instant ahora, Duration vigencia);

    /** El proveedor del canal acepto el mensaje: el codigo queda marcado como entregado. */
    void marcarEntregado(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora);

    /** El canal fallo: no queda un codigo vivo que nadie recibio. */
    void descartar(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora);

    /** {@code true} si hay un codigo vivo de la persona para ESA operacion y el proveedor lo acepto. */
    boolean entregado(UUID usuarioId, OperacionAConfirmar operacion, Instant ahora);

    /**
     * Cuando salio el ultimo codigo de esa persona que no se uso bien (el vivo, el errado o el vencido): entre los de entrar si
     * {@code operacion} es el ingreso, y entre los de confirmar, de cualquier operacion, si no lo es.
     */
    Optional<Instant> ultimoSinUsar(UUID usuarioId, OperacionAConfirmar operacion);

    /**
     * Presenta un valor. El codigo vivo se consume en este intento (aciertes o no: reintentar sobre el mismo es lo que la
     * fuerza bruta necesita) y la comparacion es en tiempo constante. {@code false} si no hay codigo vivo para ESA operacion o no
     * coincide; el de otra operacion no se compara ni se gasta.
     */
    boolean consumir(UUID usuarioId, OperacionAConfirmar operacion, String presentado, Instant ahora);
}
