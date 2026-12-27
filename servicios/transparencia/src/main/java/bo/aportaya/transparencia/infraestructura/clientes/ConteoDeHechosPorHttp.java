package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.dominio.puertos.ConteoDeHechos;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * CU-72 · El conteo de {@code nucleo-financiero} (pacto {@code transparencia-nucleo-financiero-conteo-de-hechos}), con la
 * identidad de SERVICIO de transparencia. Cualquier fallo o cuerpo fuera de forma es «no se pudo saber».
 */
@Component
public class ConteoDeHechosPorHttp implements ConteoDeHechos {

    private final ClienteConCircuito mayor;
    private final CredencialDeServicio servicio;

    public ConteoDeHechosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.mayor = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Map<UUID, Integer>> pagina(OffsetDateTime antesDe, Optional<UUID> despuesDe, int limite) {
        String ruta = "/contabilidad/hechos/conteo-por-grupo?limite=" + limite + "&antesDe="
                + antesDe.withOffsetSameInstant(ZoneOffset.UTC)
                + despuesDe.map(g -> "&despuesDe=" + g).orElse("");
        try {
            return mayor.consultarComoServicio(ruta, JsonNode.class, servicio).flatMap(ConteoDeHechosPorHttp::leer);
        } catch (ErrorDeDominio | RestClientException noSePudo) {
            return Optional.empty();
        }
    }

    static Optional<Map<UUID, Integer>> leer(JsonNode cuerpo) {
        if (!cuerpo.path("grupos").isArray()) {
            return Optional.empty();
        }
        Map<UUID, Integer> grupos = new LinkedHashMap<>();
        try {
            for (JsonNode g : cuerpo.path("grupos")) {
                if (!g.path("hechos").isInt() || g.path("hechos").asInt() < 0) {
                    return Optional.empty();
                }
                grupos.put(
                        UUID.fromString(g.path("grupoId").asText()),
                        g.path("hechos").asInt());
            }
        } catch (IllegalArgumentException ilegible) {
            return Optional.empty();
        }
        return Optional.of(grupos);
    }
}
