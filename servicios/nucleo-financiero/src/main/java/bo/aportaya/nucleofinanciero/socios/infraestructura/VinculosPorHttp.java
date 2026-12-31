package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@code publicidad.consultarVinculo}. Siempre contesta 200: un 404 es que la ruta falta, y eso es «no se sabe». Que la respuesta
 * hable de otro negocio, de otra persona o no diga si hay vinculo, tambien.
 */
@Component
public class VinculosPorHttp implements VinculosDelNegocio {

    private static final Logger BITACORA = LoggerFactory.getLogger(VinculosPorHttp.class);
    private static final int MESES = 12;

    private final RestClient rest;
    private final CredencialDeServicio credencial;

    public VinculosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.publicidad}") String urlDePublicidad,
            @Value("${aportaya.socios.publicidad.timeout:PT2S}") Duration timeout,
            @Qualifier(ConfiguracionDeSocios.CREDENCIAL) CredencialDeServicio credencial) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.rest = constructor
                .clone()
                .requestFactory(fabrica)
                .baseUrl(urlDePublicidad)
                .build();
        this.credencial = credencial;
    }

    @Override
    @CircuitBreaker(name = "vinculos", fallbackMethod = "noSePudoSaber")
    public Vinculo entre(UUID socioId, UUID usuarioId) {
        var token = credencial.vigente();
        if (token.isEmpty()) {
            return Vinculo.NO_SE_SABE;
        }
        var cuerpo = rest.get()
                .uri("/socios/interno/{socioId}/vinculos/{usuarioId}?meses={meses}", socioId, usuarioId, MESES)
                .header("Authorization", "Bearer " + token.get())
                .retrieve()
                .body(Cuerpo.class);
        if (cuerpo == null
                || !socioId.equals(cuerpo.socioId())
                || !usuarioId.equals(cuerpo.usuarioId())
                || cuerpo.vinculado() == null) {
            throw new IllegalStateException("publicidad respondio un vinculo que no corresponde al pedido");
        }
        if (Boolean.TRUE.equals(cuerpo.faltaDeclaracion())) {
            return Vinculo.FALTA_DECLARACION;
        }
        return cuerpo.vinculado() ? Vinculo.PARTE : Vinculo.AJENA;
    }

    @SuppressWarnings("unused")
    private Vinculo noSePudoSaber(UUID socioId, UUID usuarioId, Throwable falla) {
        BITACORA.warn(
                "vinculo sin comprobar socio={} causa={}",
                socioId,
                falla.getClass().getSimpleName());
        return Vinculo.NO_SE_SABE;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cuerpo(UUID socioId, UUID usuarioId, Boolean vinculado, Boolean faltaDeclaracion) {}
}
