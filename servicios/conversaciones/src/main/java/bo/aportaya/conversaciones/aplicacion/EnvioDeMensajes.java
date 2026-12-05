package bo.aportaya.conversaciones.aplicacion;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Enviar un mensaje (CU-151), visto por quien lo dispara: la ruta REST {@code enviarMensaje} (lote L1) y el marco
 * {@code enviar} del WebSocket (lote L2, ADR-071). Lo congela la orquestadora para que los dos lotes trabajen en
 * paralelo: L1 lo implementa, L2 lo consume (y lo prueba contra un doble hasta que L1 este mergeado).
 */
public interface EnvioDeMensajes {

    /**
     * Guarda el mensaje con la conversacion bloqueada; si {@code (actor, idCliente)} ya existe en esa conversacion
     * devuelve el mismo mensaje con {@code repetido = true}.
     */
    MensajeGuardado enviar(UUID actor, UUID conversacionId, MensajeAEnviar mensaje);

    /** Latitud y longitud como decimales exactos (5 decimales), nunca double (regla 91.1.1 por analogia, C10). */
    record MensajeAEnviar(
            UUID idCliente,
            String tipo,
            String texto,
            UUID adjuntoId,
            BigDecimal latitud,
            BigDecimal longitud,
            String etiquetaUbicacion) {}

    record MensajeGuardado(UUID mensajeId, long secuencia, long version, boolean repetido) {}
}
