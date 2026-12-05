package bo.aportaya.conversaciones.aplicacion.chat;

import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.chat.AdjuntoRepositorio;
import bo.aportaya.conversaciones.infraestructura.chat.MensajeRepositorio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El limite de envio por persona (C8, AP-CU152-05): mensajes y adjuntos por minuto, de configuracion. Se cuenta en la
 * BASE (los envios de la persona en la ultima ventana), asi vale igual con varias replicas y sin estado en memoria.
 * {@code Retry-After} = lo que falta para que el mas viejo de la ventana salga de ella.
 */
@Component
public class LimiteDeEnvio {

    static final Duration VENTANA = Duration.ofMinutes(1);

    private final MensajeRepositorio mensajes;
    private final AdjuntoRepositorio adjuntos;
    private final int mensajesPorMinuto;
    private final int adjuntosPorMinuto;

    public LimiteDeEnvio(
            MensajeRepositorio mensajes,
            AdjuntoRepositorio adjuntos,
            @Value("${aportaya.conversaciones.limite-mensajes-por-minuto}") int mensajesPorMinuto,
            @Value("${aportaya.conversaciones.limite-adjuntos-por-minuto}") int adjuntosPorMinuto) {
        if (mensajesPorMinuto < 1 || adjuntosPorMinuto < 1) {
            throw new IllegalStateException("aportaya.conversaciones.limite-*-por-minuto tiene que ser >= 1");
        }
        this.mensajes = mensajes;
        this.adjuntos = adjuntos;
        this.mensajesPorMinuto = mensajesPorMinuto;
        this.adjuntosPorMinuto = adjuntosPorMinuto;
    }

    public void exigirMensaje(DSLContext dsl, UUID autor, OffsetDateTime ahora) {
        exigir(mensajes.enviadosDesde(dsl, autor, ahora.minus(VENTANA)), mensajesPorMinuto, ahora);
    }

    public void exigirAdjunto(DSLContext dsl, UUID autor, OffsetDateTime ahora) {
        exigir(adjuntos.subidosDesde(dsl, autor, ahora.minus(VENTANA)), adjuntosPorMinuto, ahora);
    }

    private static void exigir(List<OffsetDateTime> enLaVentana, int tope, OffsetDateTime ahora) {
        if (enLaVentana.size() < tope) {
            return;
        }
        // El que tiene que salir de la ventana para que entre uno nuevo.
        OffsetDateTime libera = enLaVentana.get(enLaVentana.size() - tope).plus(VENTANA);
        Duration espera = Duration.between(ahora, libera);
        throw new ErroresDelChat.LimiteDeEnvio(espera.isNegative() || espera.isZero() ? Duration.ofSeconds(1) : espera);
    }
}
