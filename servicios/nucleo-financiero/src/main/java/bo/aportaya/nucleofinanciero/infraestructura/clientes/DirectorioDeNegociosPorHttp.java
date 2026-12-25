package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@code GET /publicidad/socios/{socioId}} ({@code verPerfilDeSocio}) con el token de quien paga: devuelve la razon social
 * verificada de un socio ACTIVO y 404 para cualquier otro. Tiempo maximo y circuito; sin reintento.
 *
 * <p>Solo el 404 es «no habilitado». Red, 5xx, 401/403, circuito abierto o un cuerpo que habla de otro socio son «no se
 * pudo saber», y quien llama no paga.
 */
@Component
public class DirectorioDeNegociosPorHttp implements DirectorioDeNegocios {

    private final ClienteConCircuito publicidad;

    public DirectorioDeNegociosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.publicidad}") String urlDePublicidad,
            @Value("${aportaya.socios.publicidad.timeout:PT2S}") Duration timeout,
            ConfiguracionDeCircuito circuito) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.publicidad = new ClienteConCircuito(
                constructor.requestFactory(fabrica), urlDePublicidad, "publicidad-negocios", circuito);
    }

    @Override
    public Respuesta consultar(UUID socioId) {
        try {
            var perfil = publicidad.ejecutar(rest -> rest.get()
                    .uri("/publicidad/socios/{socioId}", socioId)
                    .headers(ClienteDeServicio::propagarElToken)
                    .retrieve()
                    .body(Perfil.class));
            if (perfil == null
                    || !socioId.equals(perfil.socioId())
                    || perfil.nombre() == null
                    || perfil.nombre().isBlank()) {
                return new NoVerificable("cuerpo que no corresponde");
            }
            return new Habilitado(perfil.nombre());
        } catch (RestClientResponseException respondio) {
            return respondio.getStatusCode().value() == HttpStatus.NOT_FOUND.value()
                    ? new NoHabilitado()
                    : new NoVerificable("estado " + respondio.getStatusCode().value());
        } catch (RuntimeException sinRespuesta) {
            return new NoVerificable(sinRespuesta.getClass().getSimpleName());
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Perfil(UUID socioId, String nombre) {}
}
