package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * {@link AccesosDeIdentidad} por identidad 2.9.0 (prefijo {@code /usuarios-de-socio}) con la identidad de SERVICIO de publicidad (regla 98.6), la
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
    public Invitacion invitar(Invitado invitado, UUID socioId, String clave) {
        // En orden fijo: un reintento con la misma clave tiene que mandar los mismos bytes.
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("correo", invitado.correo());
        cuerpo.put("nombre", invitado.nombre());
        cuerpo.put("socioComercialId", socioId.toString());
        if (invitado.telefono() != null) {
            cuerpo.put("telefono", invitado.telefono());
        }
        if (invitado.fechaNacimiento() != null) {
            cuerpo.put("fechaNacimiento", invitado.fechaNacimiento().toString());
        }
        return invitacion("/usuarios-de-socio/invitaciones", cuerpo, clave);
    }

    @Override
    public Invitacion reenviar(UUID usuarioId, String clave) {
        return invitacion("/usuarios-de-socio/" + usuarioId + "/reenvio", Map.of(), clave);
    }

    @Override
    public Invitacion habilitar(UUID usuarioId, String clave) {
        return invitacion("/usuarios-de-socio/" + usuarioId + "/acceso", Map.of(), clave);
    }

    private Invitacion invitacion(String ruta, Map<String, Object> cuerpo, String clave) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Invitacion.noDisponible();
        }
        JsonNode r;
        try {
            r = cliente.ejecutar(rest -> rest.post()
                    .uri(ruta)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .header("Idempotency-Key", clave)
                    .body(cuerpo)
                    .retrieve()
                    .body(JsonNode.class));
        } catch (HttpClientErrorException.UnprocessableEntity rechazo) {
            return Invitacion.rechazada(codigo(rechazo.getResponseBodyAsString()));
        } catch (HttpClientErrorException.NotFound noLaConoce) {
            return Invitacion.rechazada(null);
        } catch (RuntimeException noSePudo) {
            return Invitacion.noDisponible();
        }
        try {
            return r == null || !r.hasNonNull("usuarioId")
                    ? Invitacion.noDisponible()
                    : Invitacion.hecha(
                            UUID.fromString(r.path("usuarioId").asText()),
                            r.path("invitacionEnviada").asBoolean(false));
        } catch (IllegalArgumentException noEsUuid) {
            return Invitacion.noDisponible();
        }
    }

    @Override
    public Optional<List<Persona>> consultar(Collection<UUID> usuarioIds) {
        var token = servicio.vigente();
        if (usuarioIds.isEmpty()) {
            return Optional.of(List.of());
        }
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            JsonNode r = cliente.ejecutar(rest -> rest.post()
                    .uri("/usuarios-de-socio/consulta")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .body(Map.of(
                            "usuarioIds",
                            usuarioIds.stream().distinct().map(UUID::toString).toList()))
                    .retrieve()
                    .body(JsonNode.class));
            if (r == null || !r.isArray()) {
                return Optional.empty();
            }
            List<Persona> personas = new ArrayList<>();
            for (JsonNode p : r) {
                personas.add(persona(p));
            }
            return Optional.of(List.copyOf(personas));
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    @Override
    public Busqueda buscar(String correo) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return new Busqueda(Desenlace.NO_DISPONIBLE, null);
        }
        try {
            JsonNode r = cliente.ejecutar(rest -> rest.post()
                    .uri("/usuarios-de-socio/busqueda")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .body(Map.of("correo", correo))
                    .retrieve()
                    .body(JsonNode.class));
            return new Busqueda(Desenlace.HECHO, persona(r));
        } catch (HttpClientErrorException.NotFound nadie) {
            return new Busqueda(Desenlace.RECHAZADO, null);
        } catch (RuntimeException noSePudo) {
            return new Busqueda(Desenlace.NO_DISPONIBLE, null);
        }
    }

    /** Un cuerpo fuera de forma lanza: quien llama lo trata como «no respondio». */
    static Persona persona(JsonNode p) {
        return new Persona(
                UUID.fromString(p.path("usuarioId").asText()),
                obligatorio(p, "nombres"),
                p.path("apellidos").asText(""),
                p.hasNonNull("correoEnmascarado") ? p.path("correoEnmascarado").asText() : null,
                obligatorio(p, "nivelKyc"),
                EstadoDeAcceso.valueOf(obligatorio(p, "estadoDeAcceso")),
                p.hasNonNull("invitacionVenceEn")
                        ? OffsetDateTime.parse(p.path("invitacionVenceEn").asText())
                        : null,
                p.path("personalInterno").asBoolean(false));
    }

    private static String obligatorio(JsonNode p, String campo) {
        String v = p.path(campo).asText("");
        if (v.isBlank()) {
            throw new IllegalArgumentException("identidad no informo " + campo);
        }
        return v;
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
