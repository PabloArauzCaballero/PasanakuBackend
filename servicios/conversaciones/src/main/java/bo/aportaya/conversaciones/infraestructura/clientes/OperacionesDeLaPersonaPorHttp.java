package bo.aportaya.conversaciones.infraestructura.clientes;

import bo.aportaya.conversaciones.dominio.puertos.OperacionesDeLaPersona;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@link OperacionesDeLaPersona} con lecturas que ya publican los duenos, y con el token de la PERSONA: cada servicio
 * responde solo lo de ella, asi que encontrar la operacion ahi es la prueba.
 *
 * <ul>
 *   <li>MOVIMIENTO: su billetera en BOB o USD y sus ultimos movimientos (nucleo-financiero, CU-13).
 *   <li>GRUPO: si integra el grupo (grupos, {@code consultarSiCompartenGrupo} consigo misma).
 *   <li>COMPRA: sus ultimas compras (publicidad, CU-141).
 * </ul>
 *
 * <p><b>Degradacion declarada (regla 98.2.4):</b> timeout explicito por lectura y para el total, circuito por destino y sin reintento. Lo que falle,
 * tarde o sea mas viejo que esas paginas queda sin confirmar; el ticket se abre igual. Se registra el destino y el
 * estado, nunca el identificador ni un importe.
 */
public final class OperacionesDeLaPersonaPorHttp implements OperacionesDeLaPersona {

    private static final Logger BITACORA = LoggerFactory.getLogger(OperacionesDeLaPersonaPorHttp.class);
    private static final Duration CONEXION = Duration.ofSeconds(1);
    private static final List<String> MONEDAS = List.of("BOB", "USD");

    private final Map<String, RestClient> clientes;
    private final Map<String, CircuitBreaker> circuitos;
    private final Supplier<Optional<String>> token;
    private final Duration topeTotal;
    private final Paginas paginas;

    /** Hasta donde se busca hacia atras; lo mas viejo queda sin confirmar, no como ajeno. */
    public record Paginas(int movimientos, int compras) {}

    /** @param urls la direccion de {@code nucleo-financiero}, {@code grupos} y {@code publicidad} */
    public OperacionesDeLaPersonaPorHttp(
            RestClient.Builder constructor,
            Map<String, String> urls,
            Duration tiempoMaximo,
            CircuitBreakerConfig configuracion,
            Supplier<Optional<String>> token,
            Paginas paginas) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(CONEXION);
        fabrica.setReadTimeout(tiempoMaximo);
        this.clientes = urls.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, e -> constructor
                        .clone()
                        .requestFactory(fabrica)
                        .baseUrl(e.getValue())
                        .build()));
        this.circuitos = urls.keySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        d -> d, d -> CircuitBreaker.of("soporte-a-" + d, configuracion)));
        this.token = token;
        this.topeTotal = tiempoMaximo.multipliedBy(2);
        this.paginas = paginas;
    }

    /** Con un tope para TODAS las lecturas juntas: varias lentas seguidas no se suman en la espera de la persona. */
    @Override
    public boolean confirma(String tipo, UUID id, UUID persona) {
        String bearer = token.get().orElse(null);
        if (bearer == null) {
            BITACORA.warn("soporte: {} sin confirmar (sin token de la persona)", tipo);
            return false;
        }
        var quien = new Quien(bearer, Traza.canonico(MDC.get("trazaId")));
        var lectura = new FutureTask<>(() -> busca(tipo, id, persona, quien));
        Thread.ofPlatform().daemon(true).name("soporte-operacion").start(lectura);
        try {
            return lectura.get(topeTotal.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException tarde) {
            lectura.cancel(true);
            BITACORA.warn("soporte: {} sin confirmar (paso el tope de {} ms)", tipo, topeTotal.toMillis());
        } catch (ExecutionException fallo) {
            BITACORA.warn(
                    "soporte: {} sin confirmar ({})",
                    tipo,
                    fallo.getCause().getClass().getSimpleName());
        } catch (InterruptedException cortado) {
            lectura.cancel(true);
            Thread.currentThread().interrupt();
        }
        return false;
    }

    private boolean busca(String tipo, UUID id, UUID persona, Quien quien) {
        return switch (tipo) {
            case "MOVIMIENTO" -> MONEDAS.stream().anyMatch(m -> movimientoEn(quien, m, id));
            case "GRUPO" ->
                pedir(quien, "grupos", Pertenencia.class, "/grupos/{g}/integrantes/{u}/comparte", id, persona)
                        .map(Pertenencia::comparten)
                        .orElse(false);
            case "COMPRA" ->
                pedir(quien, "publicidad", Compras.class, "/publicidad/compras/mias?limite={n}", paginas.compras())
                        .map(c -> c.items().stream().anyMatch(x -> id.equals(x.compraId())))
                        .orElse(false);
            default -> false;
        };
    }

    private boolean movimientoEn(Quien quien, String moneda, UUID id) {
        return pedir(quien, "nucleo-financiero", Cuenta.class, "/billetera/cuentas/propia?moneda={m}", moneda)
                .flatMap(c -> pedir(
                        quien,
                        "nucleo-financiero",
                        Movimientos.class,
                        "/billetera/{c}/movimientos?limite={n}",
                        c.cuentaId(),
                        paginas.movimientos()))
                .map(m -> m.movimientos().stream().anyMatch(x -> id.equals(x.id())))
                .orElse(false);
    }

    /** Lo de la peticion que hace falta en el otro hilo: ni el token ni la traza se heredan solos. */
    private record Quien(String bearer, Optional<String> traza) {}

    /** Vacio ante un 4xx de negocio (no tiene esa cuenta, no existe); lo demas se propaga y no confirma. */
    private <T> Optional<T> pedir(Quien quien, String destino, Class<T> tipo, String ruta, Object... valores) {
        try {
            return Optional.ofNullable(circuitos.get(destino).executeSupplier(() -> clientes.get(destino)
                    .get()
                    .uri(ruta, valores)
                    .headers(h -> {
                        h.setBearerAuth(quien.bearer());
                        quien.traza().ifPresent(t -> h.set("X-Request-Id", t));
                    })
                    .retrieve()
                    .body(tipo)));
        } catch (RestClientResponseException respondio) {
            int estado = respondio.getStatusCode().value();
            if (estado == 404 || estado == 422) {
                return Optional.empty();
            }
            BITACORA.warn("soporte: {} respondio {}", destino, estado);
            throw respondio;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cuenta(UUID cuentaId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Movimientos(List<Movimiento> movimientos) {
        Movimientos {
            movimientos = movimientos == null ? List.of() : movimientos;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Movimiento(UUID id) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Pertenencia(boolean comparten) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Compras(List<Compra> items) {
        Compras {
            items = items == null ? List.of() : items;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Compra(UUID compraId) {}
}
