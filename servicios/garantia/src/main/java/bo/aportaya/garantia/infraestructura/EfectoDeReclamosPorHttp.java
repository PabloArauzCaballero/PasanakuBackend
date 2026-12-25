package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.puertos.EfectoDeReclamos;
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
 * {@link EfectoDeReclamos} por {@code GET /reclamos/usuarios/{id}/frena-deuda} de {@code cumplimiento}, con la identidad de
 * SERVICIO de garantia (regla 98.6) y el permiso {@code RECLAMO_FRENO_LEER}, que solo abre esa ruta. Pacto {@code
 * garantia-cumplimiento-reclamo-que-frena}.
 *
 * <p>PROCEDE y FRENA salen solo de un 200 entendible de la persona por la que se pregunto. Todo lo demas es NO_SE_SUPO: sin
 * credencial, red, timeout, circuito abierto, 4xx, 5xx, cuerpo ilegible, otra persona. Sin reintento: la consulta se repite
 * sola en el proximo pedido.
 */
@Component
public class EfectoDeReclamosPorHttp implements EfectoDeReclamos {

    private final ClienteConCircuito cumplimiento;
    private final CredencialDeServicio servicio;

    public EfectoDeReclamosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.cumplimiento}") String urlDeCumplimiento,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cumplimiento = new ClienteConCircuito(constructor.clone(), urlDeCumplimiento, "cumplimiento", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia {@code cumplimiento}. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cumplimiento.estado();
    }

    @Override
    public Decision sobreLaDeudaDe(UUID usuarioId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Decision.NO_SE_SUPO;
        }
        try {
            return leer(
                    cumplimiento.ejecutar(rest -> rest.get()
                            .uri("/reclamos/usuarios/{id}/frena-deuda", usuarioId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .retrieve()
                            .body(JsonNode.class)),
                    usuarioId);
        } catch (RuntimeException noSePudo) {
            return Decision.NO_SE_SUPO;
        }
    }

    private static Decision leer(JsonNode cuerpo, UUID usuarioId) {
        boolean entendible = cuerpo != null
                && usuarioId.toString().equals(cuerpo.path("usuarioId").asText())
                && cuerpo.path("frena").isBoolean();
        if (!entendible) {
            return Decision.NO_SE_SUPO;
        }
        return cuerpo.path("frena").asBoolean() ? Decision.FRENA : Decision.PROCEDE;
    }
}
