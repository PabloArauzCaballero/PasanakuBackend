package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.nucleofinanciero.dominio.puertos.PertenenciaAGrupos;
import bo.aportaya.nucleofinanciero.socios.infraestructura.ConfiguracionDeSocios;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
 * {@code GET /grupos/{grupoId}/personas/{usuarioId}/pertenencia} ({@code consultarPertenencia}) con la identidad de servicio de
 * nucleo ({@code SERVICIO_NUCLEO_FINANCIERO}, la misma que usa hacia publicidad). Tiempo maximo y circuito; sin reintento. Sin
 * credencial no sale ninguna peticion. Todo lo que no sea una respuesta sobre ESTE grupo y ESTA persona es «no se sabe».
 */
@Component
public class PertenenciaAGruposPorHttp implements PertenenciaAGrupos {

    private static final Logger BITACORA = LoggerFactory.getLogger(PertenenciaAGruposPorHttp.class);

    private final ClienteConCircuito grupos;
    private final CredencialDeServicio credencial;

    public PertenenciaAGruposPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.grupos}") String urlDeGrupos,
            @Value("${aportaya.grupos.pertenencia.timeout:PT2S}") Duration timeout,
            ConfiguracionDeCircuito circuito,
            @Qualifier(ConfiguracionDeSocios.CREDENCIAL) CredencialDeServicio credencial) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.grupos = new ClienteConCircuito(
                constructor.requestFactory(fabrica), urlDeGrupos, "grupos-pertenencia", circuito);
        this.credencial = credencial;
    }

    @Override
    public Optional<Boolean> pertenece(UUID grupoId, UUID usuarioId) {
        try {
            var token = credencial.vigente();
            if (token.isEmpty()) {
                BITACORA.warn("sin credencial de servicio hacia grupos");
                return Optional.empty();
            }
            Cuerpo cuerpo = grupos.ejecutar(rest -> rest.get()
                    .uri("/grupos/{grupoId}/personas/{usuarioId}/pertenencia", grupoId, usuarioId)
                    .header("Authorization", "Bearer " + token.get())
                    .retrieve()
                    .body(Cuerpo.class));
            if (cuerpo == null || !grupoId.equals(cuerpo.grupoId()) || !usuarioId.equals(cuerpo.usuarioId())) {
                return Optional.empty();
            }
            return Optional.ofNullable(cuerpo.pertenece());
        } catch (RuntimeException sinRespuesta) {
            // Solo la clase: nada de lo que viaja en la llamada (regla 90.2.1).
            BITACORA.warn(
                    "grupos no contesto la pertenencia: {}",
                    sinRespuesta.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Cuerpo(UUID grupoId, UUID usuarioId, Boolean pertenece) {}
}
