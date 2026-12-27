package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import bo.aportaya.nucleofinanciero.dominio.puertos.NombreDelTitular;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * {@code POST /usuarios/titulares/nombre} de {@code identidad} (2.9.0) con la cuenta de servicio de nucleo; el token de
 * quien pidio el extracto viaja en {@code Token-Del-Operador} y el rastro de la lectura queda a su nombre.
 *
 * <p>Falla cerrado: sin credencial, sin sesion, red caida, 4xx, 5xx, circuito abierto o un nombre de otra persona dan
 * vacio. Al log va solo el motivo tecnico.
 */
@Component
public class NombreDelTitularPorHttp implements NombreDelTitular {

    private static final Logger BITACORA = LoggerFactory.getLogger(NombreDelTitularPorHttp.class);

    private final ClienteConCircuito identidad;
    private final CredencialDeServicio servicio;

    public NombreDelTitularPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String urlDeIdentidad,
            @Value("${aportaya.extracto.titular.timeout}") Duration timeout,
            ConfiguracionDeCircuito circuito,
            @Qualifier("credencialHaciaPublicidad") CredencialDeServicio servicio) {
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.identidad = new ClienteConCircuito(
                constructor.requestFactory(fabrica), urlDeIdentidad, "identidad-titular", circuito);
        this.servicio = servicio;
    }

    @Override
    public Optional<String> de(UUID usuarioId) {
        var operador = tokenDeLaSesion();
        if (operador.isEmpty()) {
            return sinNombre("sin sesion en la peticion");
        }
        Cuerpo cuerpo;
        try {
            var credencial = servicio.vigente();
            if (credencial.isEmpty()) {
                return sinNombre("sin credencial de servicio");
            }
            cuerpo = identidad.ejecutar(rest -> rest.post()
                    .uri("/usuarios/titulares/nombre")
                    .headers(cabeceras -> {
                        // La traza de la peticion; la credencial de nucleo pisa el token de la persona.
                        ClienteDeServicio.propagarElToken(cabeceras);
                        cabeceras.setBearerAuth(credencial.get());
                    })
                    .header("Token-Del-Operador", operador.get())
                    .body(Map.of("usuarioId", usuarioId))
                    .retrieve()
                    .body(Cuerpo.class));
        } catch (RuntimeException sinRespuesta) {
            return sinNombre(sinRespuesta.getClass().getSimpleName());
        }
        if (cuerpo == null
                || !usuarioId.equals(cuerpo.usuarioId())
                || cuerpo.nombreCompleto() == null
                || cuerpo.nombreCompleto().isBlank()) {
            return sinNombre("respuesta que no corresponde al pedido");
        }
        return Optional.of(cuerpo.nombreCompleto().strip());
    }

    private static Optional<String> tokenDeLaSesion() {
        var autenticacion = SecurityContextHolder.getContext().getAuthentication();
        return autenticacion != null && autenticacion.getPrincipal() instanceof Jwt jwt
                ? Optional.of(jwt.getTokenValue())
                : Optional.empty();
    }

    private static Optional<String> sinNombre(String motivo) {
        BITACORA.warn("No se obtuvo de identidad el nombre para un extracto: {}", motivo);
        return Optional.empty();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Cuerpo(UUID usuarioId, String nombreCompleto) {}
}
