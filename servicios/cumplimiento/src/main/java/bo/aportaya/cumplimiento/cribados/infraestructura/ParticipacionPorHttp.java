package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.ParticipacionEnExpediente;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link ParticipacionEnExpediente} por {@code GET /socios/interno/{socioId}/participacion/{usuarioId}} de publicidad, con la
 * identidad de SERVICIO de cumplimiento. FALLBACK (falla cerrado): cualquier cosa que no sea un 2xx de ESE negocio y ESA
 * persona con un booleano → SIN_SABER, y la coincidencia no se resuelve.
 */
@Component
public class ParticipacionPorHttp implements ParticipacionEnExpediente {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public ParticipacionPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.publicidad}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "publicidad", circuito);
        this.servicio = servicio;
    }

    @Override
    public Respuesta de(UUID socioId, UUID usuarioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.SIN_SABER;
        }
        JsonNode r;
        try {
            r = cliente.ejecutar(rest -> rest.get()
                    .uri("/socios/interno/{socioId}/participacion/{usuarioId}", socioId, usuarioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
        } catch (RuntimeException noSePudo) {
            return Respuesta.SIN_SABER;
        }
        if (r == null
                || !socioId.toString().equals(r.path("socioId").asText(null))
                || !usuarioId.toString().equals(r.path("usuarioId").asText(null))
                || !r.path("intervino").isBoolean()) {
            return Respuesta.SIN_SABER;
        }
        return r.path("intervino").asBoolean() ? Respuesta.INTERVINO : Respuesta.NO_INTERVINO;
    }
}
