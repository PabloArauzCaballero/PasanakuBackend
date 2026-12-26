package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.dominio.puertos.CuotasPorCobrar;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * CU-72 · {@code resueltas} de {@code aportes} (pacto {@code transparencia-aportes-puntualidad-del-grupo}), con la
 * identidad de SERVICIO de transparencia. Cualquier fallo, cuerpo fuera de forma u otro grupo es «no se pudo saber».
 */
@Component
public class CuotasPorCobrarPorHttp implements CuotasPorCobrar {

    private final ClienteConCircuito aportes;
    private final CredencialDeServicio servicio;

    public CuotasPorCobrarPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.aportes = new ClienteConCircuito(constructor, urlDeAportes, "aportes", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<Boolean> quedan(UUID grupoId) {
        try {
            return aportes.consultarComoServicio(
                            "/aportes/grupos/" + grupoId + "/puntualidad-por-participante", JsonNode.class, servicio)
                    .filter(c -> grupoId.toString().equals(c.path("grupoId").asText(null)))
                    .filter(c -> c.path("resueltas").isBoolean())
                    .map(c -> !c.path("resueltas").asBoolean());
        } catch (ErrorDeDominio | RestClientException noSePudo) {
            return Optional.empty();
        }
    }
}
