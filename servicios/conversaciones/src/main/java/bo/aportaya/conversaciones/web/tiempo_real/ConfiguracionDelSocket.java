package bo.aportaya.conversaciones.web.tiempo_real;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.ServletWebSocketHandlerRegistry;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.standard.ServletServerContainerFactoryBean;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

/**
 * Registra el canal en vivo en {@link RutaDelSocket#RUTA} con el subprotocolo {@code aportaya.chat.v1} (ADR-071).
 *
 * <p>El origen no se restringe: la app movil no manda {@code Origin} y la autenticacion no depende de cookies sino
 * del boleto del primer marco, asi que un sitio ajeno que abra el socket no tiene con que autenticarlo (no hay CSWSH
 * posible sin credencial ambiental). Un marco de texto mayor a {@code marco-max-bytes} lo corta el contenedor con 1009.
 */
@Configuration
@EnableWebSocket
public class ConfiguracionDelSocket implements WebSocketConfigurer {

    private final ManejadorDelChat manejador;

    public ConfiguracionDelSocket(ManejadorDelChat manejador) {
        this.manejador = manejador;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registro) {
        DefaultHandshakeHandler apreton = new DefaultHandshakeHandler();
        apreton.setSupportedProtocols(RutaDelSocket.SUBPROTOCOLO);
        if (registro instanceof ServletWebSocketHandlerRegistry servlet) {
            // Antes que los controladores: GET /conversaciones/{conversacionId} (REST) tambien matchea
            // /conversaciones/tiempo-real, y con el orden por omision (1) el handshake terminaba en el guard de la
            // ruta REST con 401 (humo contra Kong 3.9.1, evidencia H3.S2.M6). Solo afecta a la ruta exacta del socket.
            servlet.setOrder(Ordered.HIGHEST_PRECEDENCE);
        }
        registro.addHandler(manejador, RutaDelSocket.RUTA)
                .setHandshakeHandler(apreton)
                .setAllowedOriginPatterns("*");
    }

    @Bean
    public ServletServerContainerFactoryBean contenedorDelSocket(
            @Value("${aportaya.conversaciones.tiempo-real.marco-max-bytes}") int maximo) {
        ServletServerContainerFactoryBean contenedor = new ServletServerContainerFactoryBean();
        contenedor.setMaxTextMessageBufferSize(maximo);
        contenedor.setMaxBinaryMessageBufferSize(maximo);
        return contenedor;
    }
}
