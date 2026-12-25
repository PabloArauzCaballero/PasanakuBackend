package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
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

    /**
     * Por {@code consultarAccesosDeSocio} y no por {@code consultarNivelKyc}: esa exige el permiso de participante, que
     * una cuenta de servicio no tiene, y respondia 403 a todo (E7, C11).
     */
    @Override
    public Nivel nivelDe(UUID usuarioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Nivel.noDisponible();
        }
        JsonNode cuerpo;
        try {
            cuerpo = cliente.ejecutar(rest -> rest.post()
                    .uri("/usuarios-de-socio/consulta")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .body(Map.of("usuarioIds", List.of(usuarioId.toString())))
                    .retrieve()
                    .body(JsonNode.class));
        } catch (RuntimeException noSePudo) {
            return Nivel.noDisponible();
        }
        return leer(cuerpo, usuarioId);
    }

    static Nivel leer(JsonNode cuerpo, UUID usuarioId) {
        if (cuerpo == null || !cuerpo.isArray()) {
            return Nivel.noDisponible();
        }
        if (cuerpo.isEmpty()) {
            return Nivel.inexistente();
        }
        JsonNode persona = cuerpo.get(0);
        if (!usuarioId.toString().equals(persona.path("usuarioId").asText(null))
                || !NIVELES.contains(persona.path("nivelKyc").asText(""))) {
            return Nivel.noDisponible();
        }
        return Nivel.leido(persona.path("nivelKyc").asText());
    }
}
