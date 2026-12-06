package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.infraestructura.ClienteConCircuito;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * {@link KycDeIdentidad} por {@code GET /usuarios/{usuarioId}/kyc} de identidad, con la identidad de SERVICIO de
 * publicidad (regla 98.6), tiempo maximo y circuit breaker. FALLBACK declarado (falla cerrado): sin credencial, red,
 * timeout, circuito abierto, 401/403, 5xx, cuerpo ilegible, nivel fuera del enumerado o la respuesta de OTRA persona →
 * NO_DISPONIBLE. Solo un 404 es «no existe». En la bitacora nunca va el usuario consultado.
 */
@Component
public class KycPorHttp implements KycDeIdentidad {

    private static final Set<String> NIVELES = Set.of("NINGUNO", "BASICO", "INTERMEDIO", "COMPLETO");

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public KycPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "identidad-kyc", circuito);
        this.servicio = servicio;
    }

    @Override
    public Nivel nivelDe(UUID usuarioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Nivel.noDisponible();
        }
        JsonNode cuerpo;
        try {
            cuerpo = cliente.ejecutar(rest -> rest.get()
                    .uri("/usuarios/{id}/kyc", usuarioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.NotFound noExiste) {
            return Nivel.inexistente();
        } catch (RuntimeException noSePudo) {
            return Nivel.noDisponible();
        }
        return leer(cuerpo, usuarioId);
    }

    static Nivel leer(JsonNode cuerpo, UUID usuarioId) {
        if (cuerpo == null
                || !usuarioId.toString().equals(cuerpo.path("usuarioId").asText(null))
                || !NIVELES.contains(cuerpo.path("nivel").asText(""))) {
            return Nivel.noDisponible();
        }
        return Nivel.leido(cuerpo.path("nivel").asText());
    }
}
