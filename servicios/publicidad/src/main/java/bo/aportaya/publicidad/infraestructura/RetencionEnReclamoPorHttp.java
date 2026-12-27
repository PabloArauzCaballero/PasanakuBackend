package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Respuesta;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.dominio.RetencionEnReclamo;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * El reclamo de entrega contra {@code nucleo-financiero}, siempre con la identidad de servicio. Falla cerrado: red,
 * timeout, circuito abierto, 5xx o sin credencial es {@code NO_DISPONIBLE} y se reintenta con la misma clave.
 */
@Component
public class RetencionEnReclamoPorHttp implements RetencionEnReclamo {

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public RetencionEnReclamoPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDeNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDeNucleo, "nucleo-financiero", circuito);
        this.servicio = servicio;
    }

    @Override
    public Respuesta congelar(UUID retencionId, UUID reclamoId, String clave) {
        return pedir(
                "/billetera/retenciones/{id}/reclamo", retencionId, clave, Map.of("reclamoId", reclamoId.toString()));
    }

    @Override
    public Respuesta resolver(UUID retencionId, UUID reclamoId, String aFavorDe, String clave) {
        return pedir(
                "/billetera/retenciones/{id}/reclamo/resolucion",
                retencionId,
                clave,
                Map.of("reclamoId", reclamoId.toString(), "aFavorDe", aFavorDe));
    }

    private Respuesta pedir(String ruta, UUID retencionId, String clave, Map<String, String> cuerpo) {
        Optional<String> token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        try {
            cliente.ejecutar(rest -> rest.post()
                    .uri(ruta, retencionId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .header("Idempotency-Key", clave)
                    .body(cuerpo)
                    .retrieve()
                    .toBodilessEntity());
            return Respuesta.hecho(retencionId, null);
        } catch (RestClientResponseException respondio) {
            return respondio.getStatusCode().is4xxClientError()
                    ? Respuesta.de(RechazoDeNucleo.clasificar(respondio), RechazoDeNucleo.codigoDe(respondio))
                    : Respuesta.de(Resultado.NO_DISPONIBLE, RechazoDeNucleo.codigoDe(respondio));
        } catch (RuntimeException noSePudo) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
    }
}
