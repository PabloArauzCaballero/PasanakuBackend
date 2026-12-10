package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.infraestructura.ClienteConCircuito;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.CreadoresDeGrupo;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link CreadoresDeGrupo} por {@code GET /grupos/creadores/{usuarioId}} de {@code grupos}, con la identidad de
 * SERVICIO de publicidad (regla 98.6), tiempo maximo y circuit breaker. Falla cerrado: sin credencial, red, timeout,
 * circuito abierto, 4xx/5xx, cuerpo ilegible, tipo equivocado o respuesta de OTRA persona → SIN_RESPUESTA. En la
 * bitacora nunca va la persona consultada.
 */
@Component
public class CreadoresDeGrupoPorHttp implements CreadoresDeGrupo {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public CreadoresDeGrupoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "grupos-creadores", circuito);
        this.servicio = servicio;
    }

    @Override
    public Respuesta creoUnGrupo(UUID usuarioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.SIN_RESPUESTA;
        }
        try {
            JsonNode cuerpo = cliente.ejecutar(rest -> rest.get()
                    .uri("/grupos/creadores/{id}", usuarioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
            return leer(cuerpo, usuarioId);
        } catch (RuntimeException noSePudo) {
            return Respuesta.SIN_RESPUESTA;
        }
    }

    static Respuesta leer(JsonNode cuerpo, UUID usuarioId) {
        if (cuerpo == null) {
            return Respuesta.SIN_RESPUESTA;
        }
        JsonNode creo = cuerpo.path("creoUnGrupo");
        if (!creo.isBoolean()
                || !usuarioId.toString().equals(cuerpo.path("usuarioId").asText())) {
            return Respuesta.SIN_RESPUESTA;
        }
        return creo.asBoolean() ? Respuesta.CREO : Respuesta.NO_CREO;
    }
}
