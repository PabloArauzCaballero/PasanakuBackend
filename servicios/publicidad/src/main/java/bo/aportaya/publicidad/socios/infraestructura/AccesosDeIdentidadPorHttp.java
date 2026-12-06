package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.infraestructura.ClienteConCircuito;
import bo.aportaya.publicidad.infraestructura.ConfiguracionDeCircuito;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * {@link AccesosDeIdentidad} por identidad 1.3.0 ({@code POST /usuarios-de-socio/invitaciones} y
 * {@code POST /usuarios-de-socio/{usuarioId}/revocacion}) con la identidad de SERVICIO de publicidad (regla 98.6), la
 * MISMA {@code Idempotency-Key}, tiempo maximo y circuit breaker. FALLBACK (falla cerrado): sin credencial, red, timeout,
 * circuito abierto, 401/403, 5xx o cuerpo ilegible → NO_DISPONIBLE. Un 422 de identidad es un rechazo con su codigo
 * (solo un AP-…, nunca el mensaje). El correo va en el cuerpo, jamas en la URL ni en la bitacora (regla 90.2).
 */
@Component
public class AccesosDeIdentidadPorHttp implements AccesosDeIdentidad {

    private static final Pattern CODIGO = Pattern.compile("^AP-[A-Z0-9]+-\\d{2}$");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    public AccesosDeIdentidadPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor.clone(), url, "identidad-socios", circuito);
        this.servicio = servicio;
    }

    @Override
    public Invitacion invitar(String correo, String nombre, UUID socioId, String clave) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Invitacion.noDisponible();
        }
        JsonNode r;
        try {
            r = cliente.ejecutar(rest -> rest.post()
                    .uri("/usuarios-de-socio/invitaciones")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .header("Idempotency-Key", clave)
                    .body(Map.of("correo", correo, "nombre", nombre, "socioComercialId", socioId.toString()))
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.UnprocessableEntity rechazo) {
            return Invitacion.rechazada(codigo(rechazo.getResponseBodyAsString()));
        } catch (RuntimeException noSePudo) {
            return Invitacion.noDisponible();
        }
        try {
            return r == null || !r.hasNonNull("usuarioId")
                    ? Invitacion.noDisponible()
                    : Invitacion.hecha(UUID.fromString(r.path("usuarioId").asText()));
        } catch (IllegalArgumentException noEsUuid) {
            return Invitacion.noDisponible();
        }
    }

    @Override
    public boolean revocar(UUID usuarioId, String clave) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return false;
        }
        try {
            cliente.ejecutar(rest -> rest.post()
                    .uri("/usuarios-de-socio/{id}/revocacion", usuarioId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .header("Idempotency-Key", clave)
                    .retrieve()
                    .toBodilessEntity());
            return true;
        } catch (HttpClientErrorException.NotFound yaNoExiste) {
            return true;
        } catch (RuntimeException noSePudo) {
            return false;
        }
    }

    static String codigo(String cuerpo) {
        try {
            String c = JSON.readTree(cuerpo).path("codigo").asText("");
            return CODIGO.matcher(c).matches() ? c : "AP-CU145-05";
        } catch (Exception ilegible) {
            return "AP-CU145-05";
        }
    }
}
