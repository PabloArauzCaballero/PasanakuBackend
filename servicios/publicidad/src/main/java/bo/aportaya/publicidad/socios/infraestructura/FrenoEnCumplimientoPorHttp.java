package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.FrenoEnCumplimiento;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@link FrenoEnCumplimiento} por HTTP, con la identidad de SERVICIO. Tiempo maximo propio y corto: quien espera es
 * nucleo-financiero, que a su vez espera a publicidad. FALLBACK (falla cerrado): lo que no sea un si o un no de ESE negocio es
 * {@code SIN_SABER}.
 */
@Component
public class FrenoEnCumplimientoPorHttp implements FrenoEnCumplimiento {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public FrenoEnCumplimientoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.cumplimiento}") String url,
            @Value("${aportaya.socios.freno.timeout-cumplimiento}") Duration tiempoMaximo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(tiempoMaximo);
        fabrica.setReadTimeout(tiempoMaximo);
        // Circuito aparte del cribado: que uno falle no apaga al otro.
        this.cliente = new ClienteConCircuito(
                constructor.clone().requestFactory(fabrica), url, "cumplimiento-freno", circuito);
        this.servicio = servicio;
    }

    @Override
    public Respuesta de(UUID socioId) {
        Optional<JsonNode> r;
        try {
            r = cliente.consultarComoServicio("/cribados/contrapartes/" + socioId + "/freno", JsonNode.class, servicio);
        } catch (RuntimeException noSePudo) {
            return Respuesta.SIN_SABER;
        }
        return r.filter(n -> socioId.toString().equals(n.path("referenciaId").asText(null)))
                .map(n -> n.path("frenado"))
                .filter(JsonNode::isBoolean)
                .map(n -> n.asBoolean() ? Respuesta.FRENADO : Respuesta.LIBRE)
                .orElse(Respuesta.SIN_SABER);
    }
}
