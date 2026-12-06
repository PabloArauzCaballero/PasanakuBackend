package bo.aportaya.conversaciones.infraestructura.clientes;

import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.conversaciones.dominio.puertos.SociosDelMarketplace;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@link SociosDelMarketplace} contra publicidad 1.3.0 (ADR-070 §2, regla 98.2): {@code GET /publicidad/socios/{id}}
 * ({@code verPerfilDeSocio}) y {@code GET /publicidad/catalogo/{id}} ({@code verPublicacionDeAliado}).
 *
 * <ul>
 *   <li><b>Timeout explicito</b> ({@code aportaya.conversaciones.timeout-publicidad}, 2 s) y conexion de 1 s.
 *   <li><b>Circuit breaker</b>: abierto, no sale la llamada.
 *   <li><b>Sin reintento</b>: el que llama esta en una peticion de usuario; el reintento lo hace la persona.
 *   <li><b>Degradacion declarada</b>: 404 = no existe / no activo / no publicado; red, tiempo, 5xx, 401/403/429,
 *       circuito abierto o cuerpo ilegible = {@link DependenciaNoDisponible} (falla cerrado: AP-CU151-03).
 * </ul>
 *
 * <p>Las dos rutas exigen sesion de PARTICIPANTE: viaja el token de la PERSONA que inicia (lo da
 * {@link TokenDeLaPeticion}), nunca uno inventado. Se registra solo la ruta sin valores y el estado HTTP (regla 90.2.1).
 */
public final class SociosDelMarketplacePorHttp implements SociosDelMarketplace {

    private static final Logger BITACORA = LoggerFactory.getLogger(SociosDelMarketplacePorHttp.class);
    private static final Duration CONEXION = Duration.ofSeconds(1);
    private static final String DESTINO = "publicidad";

    private final RestClient rest;
    private final CircuitBreaker circuito;
    private final Supplier<Optional<String>> token;

    public SociosDelMarketplacePorHttp(
            RestClient.Builder constructor,
            String urlBase,
            Duration tiempoMaximo,
            CircuitBreakerConfig configuracion,
            Supplier<Optional<String>> token) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(CONEXION);
        fabrica.setReadTimeout(tiempoMaximo);
        this.rest = constructor.clone().requestFactory(fabrica).baseUrl(urlBase).build();
        this.circuito = CircuitBreaker.of("conversaciones-a-publicidad", configuracion);
        this.token = token;
        this.circuito
                .getEventPublisher()
                .onStateTransition(e -> BITACORA.warn("circuito hacia publicidad: {}", e.getStateTransition()));
    }

    @Override
    public Optional<SocioVisible> socioActivo(UUID socioId) {
        return consultar("/publicidad/socios/{id}", Perfil.class, socioId).map(p -> {
            if (p.socioId() == null || p.nombre() == null || !socioId.equals(p.socioId())) {
                throw new DependenciaNoDisponible(DESTINO, new IllegalStateException("perfil fuera de contrato"));
            }
            return new SocioVisible(p.socioId(), p.nombre(), p.logoUrl());
        });
    }

    @Override
    public boolean publicacionDelSocio(UUID publicacionId, UUID socioId) {
        return consultar("/publicidad/catalogo/{id}", Publicacion.class, publicacionId)
                .map(p -> p.aliado() != null && socioId.equals(p.aliado().socioId()))
                .orElse(false);
    }

    private <T> Optional<T> consultar(String plantilla, Class<T> tipo, UUID id) {
        String bearer = token.get().orElseThrow(() -> new DependenciaNoDisponible(DESTINO, null));
        try {
            T cuerpo = CircuitBreaker.decorateSupplier(circuito, () -> rest.get()
                            .uri(plantilla, id)
                            .headers(h -> {
                                h.setBearerAuth(bearer);
                                // Regla 98.5: la traza de la peticion viaja al dependido (la misma cabecera del
                                // gateway).
                                bo.aportaya.plataforma.dominio.Traza.canonico(org.slf4j.MDC.get("trazaId"))
                                        .ifPresent(t -> h.set("X-Request-Id", t));
                            })
                            .retrieve()
                            .body(tipo))
                    .get();
            if (cuerpo == null) {
                throw new DependenciaNoDisponible(DESTINO, new IllegalStateException("cuerpo vacio"));
            }
            return Optional.of(cuerpo);
        } catch (CallNotPermittedException abierto) {
            throw new DependenciaNoDisponible(DESTINO, abierto);
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            BITACORA.warn("{} {} respondio {}", DESTINO, plantilla, estado);
            if (estado == 404) {
                return Optional.empty();
            }
            throw new DependenciaNoDisponible(DESTINO, respondio);
        } catch (ResourceAccessException seCayo) {
            BITACORA.warn("{} {} no contesto a tiempo", DESTINO, plantilla);
            throw new DependenciaNoDisponible(DESTINO, seCayo);
        } catch (RestClientException ilegible) {
            BITACORA.warn("{} {} devolvio un cuerpo ilegible", DESTINO, plantilla);
            throw new DependenciaNoDisponible(DESTINO, ilegible);
        }
    }

    /** {@code PerfilPublicoDeSocio} 1.3.0: solo lo que el chat usa. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Perfil(UUID socioId, String nombre, String logoUrl) {}

    /** {@code PublicacionDelCatalogo} 1.3.0: solo el aliado. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Publicacion(UUID publicacionId, Aliado aliado) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Aliado(UUID socioId) {}
}
