package bo.aportaya.conversaciones.infraestructura.clientes;

import bo.aportaya.conversaciones.dominio.puertos.SociosDelMarketplace;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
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
public class ConfiguracionDeClientes {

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

    /** El mismo circuito que usan las pruebas del adaptador. */
    public static CircuitBreakerConfig circuito(int ventana, int umbral, Duration esperaAbierto) {
        return CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(ventana)
                .minimumNumberOfCalls(ventana)
                .failureRateThreshold(umbral)
                .waitDurationInOpenState(esperaAbierto)
                // Un 404 es una respuesta del contrato («no existe»), no una falla del dependido.
                .recordException(e -> !(e instanceof RestClientResponseException r
                        && r.getStatusCode().value() == 404))
                .build();
    }
}
