package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.DuenoNoDisponible;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * D-16 · cómo notificaciones le pregunta un dato a su dueño (regla 98.2), siempre con la credencial de SERVICIO
 * ({@code SERVICIO_NOTIFICACIONES}): un consumidor de Kafka o un trabajo no tienen el token de ninguna persona.
 *
 * <ul>
 *   <li><b>Tiempo máximo explícito</b> por intento (conexión 1 s, lectura {@link ResilienciaDeConsultas#tiempoMaximo}).
 *   <li><b>Reintento solo en GET</b> (lo único que expone; un GET no cambia nada): red, tiempo máximo o 5xx, con
 *       espera exponencial con jitter y tope de intentos.
 *   <li><b>Circuit breaker</b> por destino: abierto, no sale la llamada.
 *   <li><b>Degradación declarada:</b> 404 ⇒ vacío (el dueño dice que no existe); red, 5xx, circuito abierto, 401/403 o
 *       credencial ausente ⇒ {@link DuenoNoDisponible} (reintentable: el consumidor reintenta y termina en la cola
 *       muerta reprocesable; el trabajo lo deja para la próxima vuelta); otro 4xx o cuerpo ilegible ⇒
 *       {@link RespuestaFueraDeContrato} (cola muerta sin reintento). Nunca se supone una respuesta.
 * </ul>
 *
 * <p>Se registra solo el destino, la ruta sin valores y el estado HTTP: ni el cuerpo ni el token (regla 90.2.1).
 */
public final class ClienteDelDueno {

    private static final Logger BITACORA = LoggerFactory.getLogger(ClienteDelDueno.class);
    private static final Duration CONEXION = Duration.ofSeconds(1);
    private static final String CABECERA_DE_TRAZA = "X-Request-Id";

    private final RestClient rest;
    private final String destino;
    private final CredencialDeServicio credencial;
    private final CircuitBreaker circuito;
    private final Retry reintento;

    public ClienteDelDueno(
            RestClient.Builder constructor,
            String urlBase,
            String destino,
            CredencialDeServicio credencial,
            ResilienciaDeConsultas resiliencia) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(CONEXION);
        fabrica.setReadTimeout(resiliencia.tiempoMaximo());
        this.rest = constructor.clone().requestFactory(fabrica).baseUrl(urlBase).build();
        this.destino = destino;
        this.credencial = credencial;
        this.circuito = CircuitBreaker.of(
                "notificaciones-a-" + destino,
                CircuitBreakerConfig.custom()
                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(resiliencia.ventana())
                        .minimumNumberOfCalls(resiliencia.ventana())
                        .failureRateThreshold(resiliencia.umbralDeFallos())
                        .waitDurationInOpenState(resiliencia.esperaAbierto())
                        .recordException(ClienteDelDueno::esDelDependido)
                        .build());
        this.reintento = Retry.of(
                "notificaciones-a-" + destino,
                RetryConfig.custom()
                        .maxAttempts(resiliencia.intentos())
                        .intervalFunction(
                                IntervalFunction.ofExponentialRandomBackoff(resiliencia.esperaInicial(), 2.0, 0.5))
                        .retryOnException(ClienteDelDueno::esDelDependido)
                        .build());
        this.circuito
                .getEventPublisher()
                .onStateTransition(e -> BITACORA.warn("circuito hacia {}: {}", this.destino, e.getStateTransition()));
    }

    /**
     * Un GET al dueño.
     *
     * @param plantilla la ruta con {@code {variables}}; se registra tal cual, sin los valores
     * @return el cuerpo; vacío si el dueño responde 404
     */
    public <T> Optional<T> consultar(String plantilla, Class<T> tipo, UUID correlacion, Object... variables) {
        String token = credencial
                .vigente()
                .orElseThrow(() -> new DuenoNoDisponible(destino, "sin credencial de servicio (no sale la consulta)"));
        try {
            T cuerpo = Retry.decorateSupplier(reintento, CircuitBreaker.decorateSupplier(circuito, () -> rest.get()
                            .uri(plantilla, variables)
                            .headers(h -> {
                                h.setBearerAuth(token);
                                h.set(CABECERA_DE_TRAZA, correlacion.toString());
                            })
                            .retrieve()
                            .body(tipo)))
                    .get();
            if (cuerpo == null) {
                throw new RespuestaFueraDeContrato(destino, "cuerpo vacio");
            }
            return Optional.of(cuerpo);
        } catch (CallNotPermittedException abierto) {
            throw new DuenoNoDisponible(destino, "circuito abierto");
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            BITACORA.warn("{} {} respondio {}", destino, plantilla, estado);
            if (estado == 404) {
                return Optional.empty();
            }
            if (respondio.getStatusCode().is5xxServerError() || estado == 401 || estado == 403 || estado == 429) {
                throw new DuenoNoDisponible(destino, "respondio " + estado);
            }
            throw new RespuestaFueraDeContrato(destino, "respondio " + estado);
        } catch (ResourceAccessException seCayo) {
            BITACORA.warn("{} {} no contesto a tiempo", destino, plantilla);
            throw new DuenoNoDisponible(destino, "red o tiempo maximo");
        } catch (RestClientException ilegible) {
            throw new RespuestaFueraDeContrato(destino, "cuerpo ilegible");
        }
    }

    /** Para pruebas y diagnóstico: CLOSED, OPEN o HALF_OPEN. */
    CircuitBreaker.State estado() {
        return circuito.getState();
    }

    /** Red, tiempo máximo y 5xx son del dependido (se reintentan y cuentan para el circuito); un 4xx es su respuesta. */
    private static boolean esDelDependido(Throwable falla) {
        if (falla instanceof RestClientResponseException respuesta) {
            return respuesta.getStatusCode().is5xxServerError();
        }
        return falla instanceof ResourceAccessException;
    }
}
