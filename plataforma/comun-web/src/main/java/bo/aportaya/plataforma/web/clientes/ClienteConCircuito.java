package bo.aportaya.plataforma.web.clientes;

import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Como este servicio le pregunta algo a otro con tiempo maximo Y circuit breaker (regla 98.2.1 y 98.2.3).
 *
 * <p>Hace lo que {@link ClienteDeServicio} y le agrega el segundo escalon: despues de una ventana de fallos
 * seguidos deja de llamar un rato, en vez de que cada pedido espere su propio timeout contra un dependido
 * caido. {@link ClienteDeServicio} no se puede usar de base porque se traga la falla de red en un
 * {@code Optional.empty()} y el breaker nunca la veria; aca el breaker envuelve la llamada y la clasifica.
 *
 * <p>Que cuenta como FALLO del dependido: red caida o timeout, respuesta 5xx y cuerpo ilegible. Un 4xx es
 * una respuesta del negocio (no existe, no te corresponde) y NO abre el circuito.
 *
 * <p>FALLBACK declarado (falla cerrado): con el circuito abierto, la red caida o un 4xx la respuesta es
 * {@link Optional#empty()}, y quien pregunta deniega o no avanza; un 5xx se propaga como
 * {@link ServicioNoDisponible} (misma conducta que {@link ClienteDeServicio}) y un cuerpo ilegible como la excepcion
 * del cliente. Nunca se supone una respuesta buena. Los parametros salen de la configuracion
 * ({@link ConfiguracionDeCircuito}) y son SINTETICOS: los fija el dueno de cada servicio con su trafico real.
 *
 * <p>El token de quien pregunta viaja en la llamada (como en {@link ClienteDeServicio}).
 */
public final class ClienteConCircuito {

    private static final Logger BITACORA = LoggerFactory.getLogger(ClienteConCircuito.class);

    private final RestClient rest;
    private final String destino;
    private final CircuitBreaker circuito;

    public ClienteConCircuito(
            RestClient.Builder constructor, String urlBase, String destino, ConfiguracionDeCircuito configuracion) {
        this.rest = constructor.baseUrl(urlBase).build();
        this.destino = destino;
        this.circuito = CircuitBreaker.of(
                "cliente-" + destino,
                CircuitBreakerConfig.custom()
                        .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                        .slidingWindowSize(configuracion.ventana())
                        // Hasta no llenar la ventana no se juzga: un fallo aislado no es una caida.
                        .minimumNumberOfCalls(configuracion.ventana())
                        .failureRateThreshold(configuracion.umbralDeFallos())
                        .waitDurationInOpenState(configuracion.esperaAbierto())
                        .permittedNumberOfCallsInHalfOpenState(configuracion.llamadasDePrueba())
                        .recordException(ClienteConCircuito::cuentaComoFallo)
                        .build());
        // Solo el destino y la transicion: nada de lo que viaja en la llamada (regla 90.2.1).
        this.circuito
                .getEventPublisher()
                .onStateTransition(
                        evento -> BITACORA.warn("circuito hacia {}: {}", this.destino, evento.getStateTransition()));
    }

    /** Un GET al dependido; vacio si no responde, esta el circuito abierto o contesta 4xx. */
    public <T> Optional<T> consultar(String ruta, Class<T> tipo) {
        return protegida(() -> rest.get()
                .uri(ruta)
                .headers(ClienteDeServicio::propagarElToken)
                .retrieve()
                .body(tipo));
    }

    /**
     * Como {@link #consultar}, pero con el token de la identidad de SERVICIO que se le da (regla 98.6.3), no el de la
     * sesion: para las rutas de otro servicio que solo contestan a este servicio (F1.L1.M07). Mismo fallo cerrado.
     */
    public <T> Optional<T> consultarComoServicio(String ruta, Class<T> tipo, String tokenDeServicio) {
        return protegida(() -> rest.get()
                .uri(ruta)
                .headers(ClienteDeServicio::propagarTraza)
                .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + tokenDeServicio)
                .retrieve()
                .body(tipo));
    }

    /**
     * F1.L2.M14 (regla 98.6): la consulta con la identidad de SERVICIO del que pregunta ({@link CredencialDeServicio}),
     * nunca con el token de una sesion. Sin credencial vigente NO sale la peticion: vacio, y quien pregunta no avanza.
     */
    public <T> Optional<T> consultarComoServicio(String ruta, Class<T> tipo, CredencialDeServicio credencial) {
        var token = credencial.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        return consultarComoServicio(ruta, tipo, token.get());
    }

    /**
     * F1.L2.M14: el pedido con clave de idempotencia y credencial de servicio. Sin credencial no sale (vacio);
     * mismas reglas de fallo que {@link #pedir}. La clave es obligatoria: un reintento no puede duplicar el efecto.
     */
    public <T> Optional<T> pedirComoServicio(
            String ruta, Object cuerpo, String claveDeIdempotencia, Class<T> tipo, CredencialDeServicio credencial) {
        if (claveDeIdempotencia == null || claveDeIdempotencia.isBlank()) {
            throw new IllegalArgumentException("Un pedido que escribe lleva clave de idempotencia (regla 91.1.4)");
        }
        var token = credencial.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        return protegida(() -> rest.post()
                .uri(ruta)
                .headers(ClienteDeServicio::propagarTraza)
                .header(org.springframework.http.HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                .header("Idempotency-Key", claveDeIdempotencia)
                .body(cuerpo)
                .retrieve()
                .body(tipo));
    }

    /**
     * Una CONSULTA cuyo dato personal no puede viajar en la URL (regla 90.2.2): un POST con el contacto en el cuerpo y
     * sin {@code Idempotency-Key}, porque no escribe nada. Mismas reglas que {@link #consultar}.
     */
    public <T> Optional<T> consultarPorCuerpo(String ruta, Object cuerpo, Class<T> tipo) {
        return protegida(() -> rest.post()
                .uri(ruta)
                .headers(ClienteDeServicio::propagarElToken)
                .body(cuerpo)
                .retrieve()
                .body(tipo));
    }

    /** Un POST con clave de idempotencia al dependido; mismas reglas que {@link #consultar}. */
    public <T> Optional<T> pedir(String ruta, Object cuerpo, String claveDeIdempotencia, Class<T> tipo) {
        return protegida(() -> rest.post()
                .uri(ruta)
                .headers(ClienteDeServicio::propagarElToken)
                .header("Idempotency-Key", claveDeIdempotencia)
                .body(cuerpo)
                .retrieve()
                .body(tipo));
    }

    /**
     * Una llamada a medida (otro metodo, otras cabeceras) bajo el mismo circuito. A diferencia de
     * {@link #consultar}, la falla SE PROPAGA: con el circuito abierto sale un {@link ResourceAccessException},
     * igual que una red caida, para que quien llama la trate como tal.
     */
    public <T> T ejecutar(Function<RestClient, T> llamada) {
        try {
            return circuito.executeSupplier(() -> llamada.apply(rest));
        } catch (CallNotPermittedException abierto) {
            throw new ResourceAccessException("circuito abierto hacia " + destino);
        } catch (RestClientException falla) {
            if (!esDeRed(falla) || falla instanceof ResourceAccessException) {
                throw falla;
            }
            throw new ResourceAccessException(
                    "la respuesta de " + destino + " no llego completa", new java.io.IOException(falla));
        }
    }

    /** Para pruebas y diagnostico: CLOSED, OPEN o HALF_OPEN. */
    public CircuitBreaker.State estado() {
        return circuito.getState();
    }

    private <T> Optional<T> protegida(Supplier<T> llamada) {
        try {
            return Optional.ofNullable(circuito.executeSupplier(llamada));
        } catch (CallNotPermittedException abierto) {
            return Optional.empty();
        } catch (ResourceAccessException seCayo) {
            return Optional.empty();
        } catch (RestClientResponseException respondio) {
            if (respondio.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            if (respondio.getStatusCode().is4xxClientError()) {
                RespuestaAjena.registrar(destino, respondio);
                return Optional.empty();
            }
            throw RespuestaAjena.fallo(destino, respondio);
        } catch (RestClientException falla) {
            if (esDeRed(falla)) {
                return Optional.empty();
            }
            throw RespuestaAjena.ilegible(destino, falla);
        }
    }

    /**
     * Spring solo usa {@link ResourceAccessException} si la red se cae ANTES de leer la respuesta. Si las cabeceras
     * llegaron y el cuerpo no (timeout o corte a mitad), sale un {@link RestClientException} a secas con la causa
     * adentro: es la misma caida y se trata igual. Un cuerpo ilegible no trae causa de red.
     */
    static boolean esDeRed(Throwable falla) {
        for (Throwable causa = falla; causa != null; causa = causa.getCause()) {
            if (causa instanceof ResourceAccessException
                    || causa instanceof java.net.SocketTimeoutException
                    || causa instanceof java.net.SocketException
                    || causa instanceof java.net.http.HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }

    /** Red, timeout, 5xx y cuerpo ilegible son del dependido; un 4xx es una respuesta suya, valida. */
    private static boolean cuentaComoFallo(Throwable falla) {
        if (falla instanceof RestClientResponseException respuesta) {
            return respuesta.getStatusCode().is5xxServerError();
        }
        return falla instanceof RestClientException;
    }
}
