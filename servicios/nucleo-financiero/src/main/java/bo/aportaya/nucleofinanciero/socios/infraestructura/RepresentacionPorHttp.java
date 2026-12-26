package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@code GET /socios/interno/{socioId}/representantes/{usuarioId}} de publicidad (1.4.0, {@code consultarRepresentacion})
 * con el token de servicio de nucleo, timeout de 2 s y circuit breaker {@code representacion}.
 *
 * <p>Sin reintento: es una lectura que decide sobre dinero en el momento, y un reintento ciego alarga la espera de la
 * persona sin cambiar lo que se sabe. El 404 es una RESPUESTA (no representa) y no cuenta como falla para el circuito;
 * todo lo demas —timeout, conexion rechazada, 5xx, 401/403 del lado de publicidad (credencial mala), cuerpo vacio o que
 * habla de OTRO socio u otra persona— se propaga, el circuito lo cuenta y el fallback responde {@code NoVerificable}.
 * Sin credencial no sale ninguna peticion.
 */
@Component
public class RepresentacionPorHttp implements RepresentacionDeSocios {

    /** El codigo con que publicidad contesta que no hay vinculo ({@code ErrorDeSocio.noEncontrado}). */
    private static final String SIN_VINCULO = "AP-VAL-05";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final RestClient rest;
    private final CredencialDeServicio credencial;

    public RepresentacionPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.publicidad}") String urlDePublicidad,
            @Value("${aportaya.socios.publicidad.timeout:PT2S}") Duration timeout,
            @Qualifier(ConfiguracionDeSocios.CREDENCIAL) CredencialDeServicio credencial) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.rest = constructor.requestFactory(fabrica).baseUrl(urlDePublicidad).build();
        this.credencial = credencial;
    }

    @Override
    @CircuitBreaker(name = "representacion", fallbackMethod = "noSePudoSaber")
    public Veredicto consultar(UUID socioId, UUID usuarioId) {
        var token = credencial.vigente();
        if (token.isEmpty()) {
            return new NoVerificable("sin credencial de servicio hacia publicidad");
        }
        Cuerpo cuerpo;
        try {
            cuerpo = rest.get()
                    .uri("/socios/interno/{socioId}/representantes/{usuarioId}", socioId, usuarioId)
                    .header("Authorization", "Bearer " + token.get())
                    .retrieve()
                    .body(Cuerpo.class);
        } catch (RestClientResponseException respondio) {
            if (respondio.getStatusCode().value() == HttpStatus.NOT_FOUND.value() && esDePublicidad(respondio)) {
                return new NoRepresenta();
            }
            throw respondio;
        }
        return leer(cuerpo, socioId, usuarioId);
    }

    /**
     * Un 404 cualquiera (de un proxy, de una ruta que cambio) no dice que la persona sea ajena: es «no se sabe». Quien no puede
     * decidir por tener parte pasaria por ajeno.
     */
    private static boolean esDePublicidad(RestClientResponseException respondio) {
        try {
            return SIN_VINCULO.equals(JSON.readTree(respondio.getResponseBodyAsString())
                    .path("codigo")
                    .asText());
        } catch (JsonProcessingException noEsUnaRespuestaNuestra) {
            return false;
        }
    }

    /** La respuesta tiene que hablar de ESTE socio y ESTA persona, con un rol conocido; si no, no se sabe. */
    static Veredicto leer(Cuerpo cuerpo, UUID socioId, UUID usuarioId) {
        if (cuerpo == null
                || !socioId.equals(cuerpo.socioId())
                || !usuarioId.equals(cuerpo.usuarioId())
                || cuerpo.rol() == null
                || cuerpo.estadoSocio() == null) {
            throw new IllegalStateException("publicidad respondio una representacion que no corresponde al pedido");
        }
        return new Representa(cuerpo.rol(), cuerpo.estadoSocio());
    }

    @SuppressWarnings("unused")
    private Veredicto noSePudoSaber(UUID socioId, UUID usuarioId, Throwable falla) {
        return new NoVerificable(falla.getClass().getSimpleName());
    }

    /**
     * El esquema {@code Representacion} de publicidad 1.4.0. Ignora lo que no usa A PROPOSITO: el JSON del servicio es estricto,
     * y un campo que publicidad agregue dejaria a todos los negocios sin portal.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cuerpo(UUID socioId, UUID usuarioId, RolDelSocio rol, String estadoSocio) {}
}
