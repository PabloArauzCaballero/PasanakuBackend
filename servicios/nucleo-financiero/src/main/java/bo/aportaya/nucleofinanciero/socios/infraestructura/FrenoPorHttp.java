package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@code GET /socios/interno/{socioId}/freno} de publicidad ({@code consultarFrenoDelSocio}), con el token de servicio, timeout y
 * circuito propio. Cualquier cosa que no sea una respuesta completa sobre ESTE negocio —un 404 tambien— es «no se sabe».
 */
@Component
public class FrenoPorHttp implements FrenoDeSocios {

    private static final Logger BITACORA = LoggerFactory.getLogger(FrenoPorHttp.class);

    private final RestClient rest;
    private final CredencialDeServicio credencial;

    public FrenoPorHttp(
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
    @CircuitBreaker(name = "freno", fallbackMethod = "noSePudoSaber")
    public Optional<Freno> consultar(UUID socioId) {
        var token = credencial.vigente();
        if (token.isEmpty()) {
            return noSePudoSaber(socioId, new IllegalStateException("sin credencial de servicio hacia publicidad"));
        }
        var cuerpo = rest.get()
                .uri("/socios/interno/{socioId}/freno", socioId)
                .header("Authorization", "Bearer " + token.get())
                .retrieve()
                .body(Cuerpo.class);
        if (cuerpo == null
                || !socioId.equals(cuerpo.socioId())
                || cuerpo.frenado() == null
                || cuerpo.version() == null) {
            throw new IllegalStateException("publicidad respondio algo que no corresponde al pedido");
        }
        return Optional.of(new Freno(cuerpo.frenado(), cuerpo.version()));
    }

    private Optional<Freno> noSePudoSaber(UUID socioId, Throwable falla) {
        BITACORA.warn(
                "socio {} sin confirmar en publicidad: {}",
                socioId,
                falla.getClass().getSimpleName());
        return Optional.empty();
    }

    /** El esquema {@code FrenoDelSocio} de publicidad. */
    record Cuerpo(UUID socioId, Boolean frenado, Long version) {}
}
