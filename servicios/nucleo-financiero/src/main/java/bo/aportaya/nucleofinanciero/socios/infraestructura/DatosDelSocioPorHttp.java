package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * La razon social y el NIT del socio desde publicidad 1.4.0 con el token de quien opera: el operador lee
 * {@code GET /socios/expedientes/{socioId}} ({@code verExpedienteDeSocio}) y el ADMIN del portal
 * {@code GET /socios/{socioId}/perfil} ({@code verPerfilDelPortal}). Timeout de 2 s y circuito {@code datosDelSocio}.
 *
 * <p>404 es respuesta (no existe, o esa persona no lo ve). Todo lo demas (5xx, 401/403, lento, cuerpo sin razon social
 * o de otro socio) se propaga, el circuito lo cuenta y el fallback responde {@code NoVerificable}. El token no se
 * registra jamas.
 */
@Component
public class DatosDelSocioPorHttp implements DatosDelSocio {

    private final RestClient rest;

    public DatosDelSocioPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.publicidad}") String urlDePublicidad,
            @Value("${aportaya.socios.publicidad.timeout:PT2S}") Duration timeout) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.rest = constructor.requestFactory(fabrica).baseUrl(urlDePublicidad).build();
    }

    @Override
    @CircuitBreaker(name = "datosDelSocio", fallbackMethod = "noSePudoSaber")
    public Respuesta consultar(UUID socioId, QuienOpera quien, String tokenDeQuienPide) {
        if (tokenDeQuienPide == null || tokenDeQuienPide.isBlank()) {
            return new NoVerificable("sin token de quien pide");
        }
        String ruta = quien == QuienOpera.PORTAL ? "/socios/{socioId}/perfil" : "/socios/expedientes/{socioId}";
        Cuerpo cuerpo;
        try {
            cuerpo = rest.get()
                    .uri(ruta, socioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenDeQuienPide)
                    .retrieve()
                    .body(Cuerpo.class);
        } catch (RestClientResponseException respondio) {
            if (respondio.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return new NoExiste();
            }
            throw respondio;
        }
        return leer(cuerpo, socioId);
    }

    static Respuesta leer(Cuerpo cuerpo, UUID socioId) {
        if (cuerpo == null
                || !socioId.equals(cuerpo.socioId())
                || cuerpo.razonSocial() == null
                || cuerpo.razonSocial().isBlank()
                || cuerpo.nit() == null
                || cuerpo.nit().isBlank()) {
            throw new IllegalStateException("publicidad respondio datos del socio que no corresponden al pedido");
        }
        return new Identificado(cuerpo.razonSocial(), cuerpo.nit());
    }

    @SuppressWarnings("unused")
    private Respuesta noSePudoSaber(UUID socioId, QuienOpera quien, String token, Throwable falla) {
        return new NoVerificable(falla.getClass().getSimpleName());
    }

    /** Lo comun de {@code ExpedienteDeSocio} y {@code PerfilDelPortal}: el resto del cuerpo se ignora. */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    record Cuerpo(UUID socioId, String razonSocial, String nit) {}
}
