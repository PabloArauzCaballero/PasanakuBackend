package bo.aportaya.conversaciones.aplicacion.tiempo_real;

import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes;
import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeAEnviar;
import bo.aportaya.conversaciones.aplicacion.EnvioDeMensajes.MensajeGuardado;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * El marco {@code enviar} (CU-152 por el socket, ADR-071): delega en el puerto congelado {@link EnvioDeMensajes} que
 * implementa L1. Este lote no guarda mensajes: un mismo caso de uso para REST y socket, una sola regla de negocio.
 */
@Service
public class EnvioPorSocket {

    private final ObjectProvider<EnvioDeMensajes> envio;

    public EnvioPorSocket(ObjectProvider<EnvioDeMensajes> envio) {
        this.envio = envio;
    }

    public boolean disponible() {
        return envio.getIfAvailable() != null;
    }

    /** Las excepciones del caso de uso ({@code ErrorDeNegocio}, limite, dependencia caida) suben tal cual. */
    public MensajeGuardado enviar(UUID actor, UUID conversacionId, MensajeAEnviar mensaje) {
        EnvioDeMensajes puerto = envio.getIfAvailable();
        if (puerto == null) {
            throw new IllegalStateException("EnvioDeMensajes no esta en el contexto (L1)");
        }
        return puerto.enviar(actor, conversacionId, mensaje);
    }
}
