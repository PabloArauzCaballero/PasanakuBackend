package bo.aportaya.conversaciones.infraestructura.clientes;

import bo.aportaya.conversaciones.dominio.puertos.OperacionesDeLaPersona;
import bo.aportaya.conversaciones.dominio.puertos.SociosDelMarketplace;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Los clientes del chat hacia otros servicios (regla 98.2). El circuito se abre con la mitad de fallos en una ventana
 * de diez llamadas y espera treinta segundos: valores SINTETICOS, de configuracion, no medidos con trafico real.
 */
@Configuration
public class ClientesDelChat {

    @Bean
    SociosDelMarketplace sociosDelMarketplace(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.publicidad}") String url,
            @Value("${aportaya.conversaciones.timeout-publicidad}") Duration tiempoMaximo,
            @Value("${aportaya.conversaciones.circuito-publicidad.ventana}") int ventana,
            @Value("${aportaya.conversaciones.circuito-publicidad.umbral-de-fallos}") int umbral,
            @Value("${aportaya.conversaciones.circuito-publicidad.espera-abierto}") Duration esperaAbierto) {
        return new SociosDelMarketplacePorHttp(
                constructor, url, tiempoMaximo, circuito(ventana, umbral, esperaAbierto), new TokenDeLaPeticion());
    }

    @Bean
    OperacionesDeLaPersona operacionesDeLaPersona(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String nucleo,
            @Value("${aportaya.servicios.grupos}") String grupos,
            @Value("${aportaya.servicios.publicidad}") String publicidad,
            @Value("${aportaya.conversaciones.timeout-referencia}") Duration tiempoMaximo,
            @Value("${aportaya.conversaciones.referencia.movimientos}") int movimientos,
            @Value("${aportaya.conversaciones.referencia.compras}") int compras,
            @Value("${aportaya.conversaciones.circuito-publicidad.ventana}") int ventana,
            @Value("${aportaya.conversaciones.circuito-publicidad.umbral-de-fallos}") int umbral,
            @Value("${aportaya.conversaciones.circuito-publicidad.espera-abierto}") Duration esperaAbierto) {
        return new OperacionesDeLaPersonaPorHttp(
                constructor,
                Map.of("nucleo-financiero", nucleo, "grupos", grupos, "publicidad", publicidad),
                tiempoMaximo,
                circuito(ventana, umbral, esperaAbierto),
                new TokenDeLaPeticion(),
                new OperacionesDeLaPersonaPorHttp.Paginas(movimientos, compras));
    }

    /**
     * Respuestas sobre este pedido y esta persona («no existe», «no aplica», «no puede», «pidio demasiado»), no fallas del
     * servicio: si contaran, unas pocas cuentas suspendidas le cerrarian el paso a todas las demas.
     */
    private static final Set<Integer> SOBRE_ESTE_PEDIDO = Set.of(401, 403, 404, 422, 429);

    /** El mismo circuito que usan las pruebas del adaptador. */
    public static CircuitBreakerConfig circuito(int ventana, int umbral, Duration esperaAbierto) {
        return CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(ventana)
                .minimumNumberOfCalls(ventana)
                .failureRateThreshold(umbral)
                .waitDurationInOpenState(esperaAbierto)
                .recordException(e -> !(e instanceof RestClientResponseException r
                        && SOBRE_ESTE_PEDIDO.contains(r.getStatusCode().value())))
                .build();
    }
}
