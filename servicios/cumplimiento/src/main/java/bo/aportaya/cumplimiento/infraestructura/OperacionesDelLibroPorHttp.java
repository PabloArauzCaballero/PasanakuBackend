package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Las operaciones confirmadas de {@code nucleo-financiero} ({@code GET /billetera/operaciones-confirmadas}, contrato
 * 3.28.0), con la identidad {@code SERVICIO_CUMPLIMIENTO}, tiempo maximo y circuit breaker.
 *
 * <p>FALLBACK declarado: sin credencial, red caida, timeout, circuito abierto, 401, 403, 5xx o un cuerpo fuera de contrato
 * → {@link LibroNoDisponible}. Ninguno se lee como «no hubo operaciones»: el aviso se reintenta y la puesta al dia vuelve a
 * preguntar. El motivo nunca lleva importes ni personas (regla 90.2.1).
 */
@Component
public class OperacionesDelLibroPorHttp implements OperacionesDelLibro {

    private static final Pattern IMPORTE = Pattern.compile("^\\d+\\.\\d{2}$");
    private static final Set<String> MONEDAS = Set.of("BOB", "USD");
    private static final int POR_PAGINA = 500;
    private static final String RUTA = "/billetera/operaciones-confirmadas";

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public OperacionesDelLibroPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero-libro", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Operacion> ver(UUID transaccionId) {
        JsonNode cuerpo;
        try {
            cuerpo = preguntar(token -> cliente.ejecutar(rest -> rest.get()
                    .uri(RUTA + "/{id}", transaccionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .retrieve()
                    .body(JsonNode.class)));
        } catch (HttpClientErrorException.NotFound noExiste) {
            return Optional.empty();
        }
        Operacion operacion = leer(cuerpo);
        if (!operacion.transaccionId().equals(transaccionId)) {
            throw new LibroNoDisponible("respondio por otra operacion");
        }
        return Optional.of(operacion);
    }

    @Override
    public List<Operacion> despuesDe(long secuencia, int limite) {
        return pagina(secuencia, RUTA + "?despuesDe={desde}&limite={limite}", secuencia, limite);
    }

    @Override
    public List<Operacion> deLaPersona(UUID titularId, OffsetDateTime desde) {
        List<Operacion> todas = new ArrayList<>();
        long secuencia = 0;
        while (true) {
            var pagina = pagina(
                    secuencia,
                    "/billetera/personas/{id}/operaciones-confirmadas?desde={desde}&despuesDe={tras}&limite={limite}",
                    titularId,
                    desde.toInstant(),
                    secuencia,
                    POR_PAGINA);
            todas.addAll(pagina);
            if (pagina.size() < POR_PAGINA) {
                return todas;
            }
            secuencia = pagina.getLast().secuencia();
        }
    }

    private List<Operacion> pagina(long secuencia, String ruta, Object... parametros) {
        JsonNode cuerpo = preguntar(token -> cliente.ejecutar(rest -> rest.get()
                .uri(ruta, parametros)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .retrieve()
                .body(JsonNode.class)));
        if (cuerpo == null || !cuerpo.path("operaciones").isArray()) {
            throw new LibroNoDisponible("la pagina no cumple el contrato");
        }
        List<Operacion> operaciones = new ArrayList<>();
        long anterior = secuencia;
        for (JsonNode fila : cuerpo.path("operaciones")) {
            Operacion operacion = leer(fila);
            if (operacion.secuencia() <= anterior) {
                throw new LibroNoDisponible("la pagina no viene en orden");
            }
            anterior = operacion.secuencia();
            operaciones.add(operacion);
        }
        return operaciones;
    }

    private JsonNode preguntar(Function<String, JsonNode> pedido) {
        String token = servicio.vigente().orElseThrow(() -> new LibroNoDisponible("sin credencial de servicio"));
        try {
            return pedido.apply(token);
        } catch (HttpClientErrorException.NotFound noExiste) {
            throw noExiste;
        } catch (RuntimeException noSePudo) {
            throw new LibroNoDisponible(noSePudo.getClass().getSimpleName());
        }
    }

    private static Operacion leer(JsonNode n) {
        try {
            String importe = n.path("monto").path("monto").asText("");
            String moneda = n.path("monto").path("moneda").asText("");
            String tipo = n.path("tipo").asText("");
            if (!IMPORTE.matcher(importe).matches()
                    || !MONEDAS.contains(moneda)
                    || tipo.isBlank()
                    || !n.path("secuencia").canConvertToLong()
                    || n.path("secuencia").asLong() < 1) {
                throw new LibroNoDisponible("la operacion no cumple el contrato");
            }
            return new Operacion(
                    UUID.fromString(n.path("transaccionId").asText()),
                    n.path("secuencia").asLong(),
                    tipo,
                    n.hasNonNull("titularId")
                            ? Optional.of(UUID.fromString(n.get("titularId").asText()))
                            : Optional.empty(),
                    new BigDecimal(importe),
                    moneda,
                    OffsetDateTime.parse(n.path("ocurridaEn").asText()));
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException fueraDeForma) {
            throw new LibroNoDisponible("la operacion no cumple el contrato");
        }
    }
}
