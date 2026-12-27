package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.DevolucionDelReclamo;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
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
 * La devolucion, preguntada a {@code tarifas} por su contrato en vez de leer su base (regla 98.1.1), con la identidad de servicio
 * de cumplimiento, tiempo maximo y circuit breaker; sin reintento, porque quien responde el reclamo vuelve a probar.
 *
 * <p>Falla cerrado: solo un 422 con {@code AP-CU33-05} es «no existe». Un 404 es una ruta que falta y, como todo lo demas que
 * no se entienda, es {@link Respuesta#noDisponible()}.
 */
@Component
public class DevolucionDelReclamoPorHttp implements DevolucionDelReclamo {

    private static final Pattern IMPORTE = Pattern.compile("^\\d+\\.\\d{2}$");
    private static final Set<String> MONEDAS = Set.of("BOB", "USD");
    private static final String INEXISTENTE = "AP-CU33-05";

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public DevolucionDelReclamoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.tarifas}") String urlDeTarifas,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeTarifas, "tarifas", circuito);
        this.servicio = servicio;
    }

    @Override
    public Respuesta ver(UUID devolucionId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.noDisponible();
        }
        try {
            return leer(
                    cliente.ejecutar(rest -> rest.get()
                            .uri("/comisiones/devoluciones/{id}/para-el-reclamo", devolucionId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .retrieve()
                            .body(JsonNode.class)),
                    devolucionId);
        } catch (HttpClientErrorException.UnprocessableEntity regla) {
            return regla.getResponseBodyAsString().contains('"' + INEXISTENTE + '"')
                    ? Respuesta.inexistente()
                    : Respuesta.noDisponible();
        } catch (RuntimeException noSePudo) {
            return Respuesta.noDisponible();
        }
    }

    /** Cualquier cosa fuera de forma, o de otra devolucion, es «no se pudo saber». */
    static Respuesta leer(JsonNode cuerpo, UUID devolucionId) {
        if (cuerpo == null
                || !devolucionId.toString().equals(cuerpo.path("devolucionId").asText(null))
                || !cuerpo.has("reclamoId")
                || !IMPORTE.matcher(cuerpo.path("monto").path("monto").asText(""))
                        .matches()
                || !MONEDAS.contains(cuerpo.path("monto").path("moneda").asText(""))
                || !cuerpo.path("estado").isTextual()) {
            return Respuesta.noDisponible();
        }
        return Respuesta.hallada(new Devolucion(
                devolucionId,
                cuerpo.path("reclamoId").isNull()
                        ? null
                        : UUID.fromString(cuerpo.path("reclamoId").asText()),
                UUID.fromString(cuerpo.path("usuarioId").asText()),
                new BigDecimal(cuerpo.path("monto").path("monto").asText()),
                cuerpo.path("monto").path("moneda").asText(),
                cuerpo.path("estado").asText()));
    }
}
