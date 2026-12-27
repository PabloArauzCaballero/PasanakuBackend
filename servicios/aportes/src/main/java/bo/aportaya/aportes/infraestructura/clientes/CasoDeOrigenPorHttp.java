package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.CasoDeOrigen;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Le pregunta al dueño del caso si es de esa persona, con la identidad de servicio de {@code aportes}, tiempo maximo y circuit
 * breaker; sin reintento, porque quien pide vuelve a probar. Todo lo que no sea un 200 legible es «no contesto» (falla cerrado).
 */
@Component
public class CasoDeOrigenPorHttp implements CasoDeOrigen {

    private final ClienteConCircuito cumplimiento;
    private final ClienteConCircuito conversaciones;
    private final CredencialDeServicio servicio;

    public CasoDeOrigenPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.cumplimiento}") String urlDeCumplimiento,
            @Value("${aportaya.servicios.conversaciones}") String urlDeConversaciones,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cumplimiento =
                new ClienteConCircuito(constructor.clone(), urlDeCumplimiento, "cumplimiento-caso", circuito);
        this.conversaciones =
                new ClienteConCircuito(constructor.clone(), urlDeConversaciones, "conversaciones-caso", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Boolean> esDe(Origen origen, UUID usuarioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        var cliente = "RECLAMO".equals(origen.clase()) ? cumplimiento : conversaciones;
        String ruta = "RECLAMO".equals(origen.clase())
                ? "/reclamos/{id}/titular/{usuarioId}"
                : "/conversaciones/tickets-de-soporte/{id}/titular/{usuarioId}";
        try {
            JsonNode cuerpo = cliente.ejecutar(rest -> rest.get()
                    .uri(ruta, origen.id(), usuarioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class));
            return Optional.ofNullable(cuerpo)
                    .map(c -> c.path("propio"))
                    .filter(JsonNode::isBoolean)
                    .map(JsonNode::asBoolean);
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }
}
