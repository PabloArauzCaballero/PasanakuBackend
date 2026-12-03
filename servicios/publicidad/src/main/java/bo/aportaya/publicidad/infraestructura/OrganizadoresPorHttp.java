package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.Organizadores;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * El estado de un organizador preguntado a {@code organizador} por su contrato
 * ({@code GET /estado-de-organizadores/{organizadorId}}, H4.S5.M3) en vez de leer su base (regla 98.1.1).
 *
 * <p>Con la identidad de SERVICIO de publicidad ({@code SERVICIO_PUBLICIDAD}, ADR-024), nunca con el token de la sesion
 * (regla 98.6): quien da de alta anunciantes o modera no tiene por que poder leer organizadores. Tiempo maximo y
 * circuit breaker ({@link ClienteConCircuito}); sin reintento.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, 401, 403, 5xx, cuerpo
 * ilegible, estado fuera del enumerado o la respuesta de OTRO organizador → NO_DISPONIBLE, y CU-110 no da de alta /
 * CU-112 no deja moderar. Solo un 404 es «no existe».
 */
@Component
public class OrganizadoresPorHttp implements Organizadores {

    private static final Set<String> ESTADOS = Set.of(
            "POSTULADO",
            "CAPACITACION_PENDIENTE",
            "HABILITADO",
            "LIMITADO",
            "SUSPENDIDO",
            "EN_EVALUACION",
            "DESHABILITADO",
            "RETIRADO");

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public OrganizadoresPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.organizador}") String urlDeOrganizador,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeOrganizador, "organizador", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia {@code organizador}. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    @Override
    public Respuesta consultar(UUID organizadorId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.noDisponible();
        }
        JsonNode cuerpo;
        try {
            cuerpo = cliente.ejecutar(rest -> rest.get()
                    .uri("/estado-de-organizadores/{id}", organizadorId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.NotFound noExiste) {
            return Respuesta.inexistente();
        } catch (RuntimeException noSePudo) {
            return Respuesta.noDisponible();
        }
        return leer(cuerpo, organizadorId);
    }

    /** La lectura de referencia del contrato: cualquier cosa fuera de forma es «no se pudo saber». */
    static Respuesta leer(JsonNode cuerpo, UUID organizadorId) {
        if (cuerpo == null
                || !organizadorId.toString().equals(cuerpo.path("organizadorId").asText(null))
                || !ESTADOS.contains(cuerpo.path("estado").asText(""))) {
            return Respuesta.noDisponible();
        }
        try {
            return Respuesta.leido(new Organizador(
                    organizadorId,
                    UUID.fromString(cuerpo.path("usuarioId").asText()),
                    cuerpo.path("estado").asText()));
        } catch (IllegalArgumentException noEsUuid) {
            return Respuesta.noDisponible();
        }
    }
}
