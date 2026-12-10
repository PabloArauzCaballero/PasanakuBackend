package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.cumplimiento.dominio.ConsumoDeLimites;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * El consumo de limites de una billetera, preguntado a {@code nucleo-financiero} por su contrato
 * ({@code GET /billetera/{cuentaId}/consumo-de-limites}, H4.S5.M2) en vez de leer su base (regla 98.1.1).
 *
 * <p>Con la identidad de SERVICIO de cumplimiento ({@code SERVICIO_CUMPLIMIENTO}, ADR-024), nunca con el token de una
 * sesion (regla 98.6). Tiempo maximo y circuit breaker ({@link ClienteConCircuito}); sin reintento: la lectura se
 * repite sola en la proxima evaluacion.
 *
 * <p>FALLBACK declarado (falla CERRADO, regla 91 y lote I): sin credencial, red caida, timeout, circuito abierto, 401,
 * 403, 5xx, cuerpo ilegible, tipos equivocados, importe negativo o sin moneda valida, o una respuesta de OTRA cuenta →
 * {@link ConsumoDeLimites.Respuesta#noDisponible()}, y CU-40 deniega. Solo un 404 es «la cuenta no existe». Nunca se
 * supone «consumo cero» porque el dueno no contesto.
 */
@Component
public class ConsumoDeLimitesPorHttp implements ConsumoDeLimites {

    private static final Pattern IMPORTE = Pattern.compile("^\\d+\\.\\d{2}$");
    private static final Set<String> MONEDAS = Set.of("BOB", "USD");

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public ConsumoDeLimitesPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia y una credencial a medida: la usan las pruebas del adaptador. */
    ConsumoDeLimitesPorHttp(RestClient.Builder constructor, String urlDelNucleo, CredencialDeServicio servicio) {
        this(constructor, urlDelNucleo, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia {@code nucleo-financiero}. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    @Override
    public Respuesta de(UUID cuentaBilleteraId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.noDisponible();
        }
        JsonNode cuerpo;
        try {
            cuerpo = cliente.ejecutar(rest -> rest.get()
                    .uri("/billetera/{id}/consumo-de-limites", cuentaBilleteraId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.NotFound noExiste) {
            return Respuesta.inexistente();
        } catch (RuntimeException noSePudo) {
            return Respuesta.noDisponible();
        }
        return leer(cuerpo, cuentaBilleteraId);
    }

    /** La lectura de referencia del contrato: cualquier cosa fuera de forma es «no se pudo saber». */
    static Respuesta leer(JsonNode cuerpo, UUID cuentaBilleteraId) {
        if (cuerpo == null
                || !cuentaBilleteraId.toString().equals(cuerpo.path("cuentaId").asText(null))
                || !cuerpo.path("nivelDebidaDiligencia").isTextual()
                || cuerpo.path("nivelDebidaDiligencia").asText().isBlank()
                || !cuerpo.path("consumos").isArray()) {
            return Respuesta.noDisponible();
        }
        List<Consumo> consumos = new ArrayList<>();
        for (JsonNode c : cuerpo.path("consumos")) {
            JsonNode monto = c.path("montoAcumulado");
            if (!c.path("limiteId").isTextual()
                    || !monto.path("monto").isTextual()
                    || !IMPORTE.matcher(monto.path("monto").asText()).matches()
                    || !MONEDAS.contains(monto.path("moneda").asText(""))
                    || !c.path("cantidadAcumulada").canConvertToInt()
                    || c.path("cantidadAcumulada").asInt() < 0) {
                return Respuesta.noDisponible();
            }
            UUID limiteId;
            try {
                limiteId = UUID.fromString(c.path("limiteId").asText());
            } catch (IllegalArgumentException noEsUuid) {
                return Respuesta.noDisponible();
            }
            consumos.add(new Consumo(
                    limiteId,
                    new BigDecimal(monto.path("monto").asText()),
                    monto.path("moneda").asText(),
                    c.path("cantidadAcumulada").asInt()));
        }
        return Respuesta.leida(new Lectura(
                cuentaBilleteraId, cuerpo.path("nivelDebidaDiligencia").asText(), consumos));
    }
}
