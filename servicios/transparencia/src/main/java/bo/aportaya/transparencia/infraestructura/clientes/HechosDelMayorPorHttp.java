package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import bo.aportaya.transparencia.dominio.puertos.HechosRechazados;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Los hechos de dinero de un grupo, preguntados a sus duenos por contrato en vez de aceptarlos de quien llama (CU-72,
 * F4.L5.M52, regla 98.1.1): los asientos a {@code nucleo-financiero} ({@code consultarHechosDelGrupo}) y las excepciones
 * de conciliacion abiertas a {@code aportes} ({@code consultarExcepcionesDelGrupo}, R-BIL-12). Dos saltos paralelos desde
 * transparencia, ninguno encadenado (regla 98.2.5). Pactos: {@code transparencia-nucleo-financiero-hechos-del-grupo} y
 * {@code transparencia-aportes-excepciones-del-grupo}.
 *
 * <p>Con la identidad de SERVICIO de transparencia ({@code SERVICIO_TRANSPARENCIA}, ADR-024), nunca con el token de la
 * sesion (regla 98.6). Tiempo maximo y circuit breaker por dueno ({@link ClienteConCircuito}); sin reintento: sellar se
 * reintenta entero.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, 5xx, cuerpo ilegible, un
 * hecho mal formado o la respuesta de OTRO grupo o periodo → vacio, y CU-72 no sella. Un pedido que el dueno RECHAZA (4xx,
 * salvo los que se arreglan solos: ver {@link #PASAJEROS}) sale como {@link HechosRechazados} con su codigo. Un grupo sin hechos
 * es una respuesta VALIDA (lista vacia): quien sella decide que un bloque vacio no se firma. Nunca se supone «no hubo
 * nada» ni «no hay excepciones» porque el dueno no contesto.
 */
@Component
public class HechosDelMayorPorHttp implements HechosDelMayor {

    /**
     * 4xx que no hablan del pedido: el token se renueva (401), el dueno todavia no publico la ruta en este despliegue (404:
     * un grupo sin hechos responde 200), tardo (408) o pidio esperar (429).
     */
    private static final Set<Integer> PASAJEROS = Set.of(401, 404, 408, 429);

    private static final Pattern CODIGO = Pattern.compile("\"codigo\"\\s*:\\s*\"(AP-[A-Z0-9-]{1,20})\"");

    private final ClienteConCircuito mayor;
    private final ClienteConCircuito aportes;
    private final CredencialDeServicio servicio;

    @Autowired
    public HechosDelMayorPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.mayor = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero", circuito);
        this.aportes = new ClienteConCircuito(constructor, urlDeAportes, "aportes", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado de los circuitos hacia los dos duenos. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDelMayor() {
        return mayor.estado();
    }

    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDeAportes() {
        return aportes.estado();
    }

    @Override
    public Optional<HechosDelPeriodo> de(UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        var d = desde.withOffsetSameInstant(ZoneOffset.UTC).toString();
        var h = hasta.withOffsetSameInstant(ZoneOffset.UTC).toString();
        var hechos = pedir(mayor, rest -> rest.get().uri(u -> u.path("/contabilidad/grupos/{grupoId}/hechos")
                        .queryParam("desde", "{desde}")
                        .queryParam("hasta", "{hasta}")
                        .build(grupoId, d, h)))
                .flatMap(cuerpo -> leerHechos(cuerpo, grupoId, desde, hasta));
        if (hechos.isEmpty()) {
            return Optional.empty();
        }
        var abiertas = pedir(aportes, rest -> rest.get()
                        .uri(u -> u.path("/aportes/grupos/{grupoId}/excepciones-de-conciliacion")
                                .queryParam("desde", "{desde}")
                                .queryParam("hasta", "{hasta}")
                                .build(grupoId, d, h)))
                .flatMap(cuerpo -> leerExcepciones(cuerpo, grupoId, desde, hasta));
        return abiertas.map(n -> new HechosDelPeriodo(hechos.get(), n));
    }

    @Override
    public Optional<PrimerHecho> primero(UUID grupoId) {
        return pedir(mayor, rest -> rest.get().uri(u -> u.path("/contabilidad/grupos/{grupoId}/hechos/primero")
                        .build(grupoId)))
                .flatMap(cuerpo -> leerPrimero(cuerpo, grupoId));
    }

    /** Sin {@code ocurridoEn} no hay hechos todavia; con uno que no es una fecha, no se pudo saber. */
    static Optional<PrimerHecho> leerPrimero(JsonNode cuerpo, UUID grupoId) {
        if (!grupoId.toString().equals(cuerpo.path("grupoId").asText(null))) {
            return Optional.empty();
        }
        var cuando = cuerpo.path("ocurridoEn");
        if (cuando.isMissingNode() || cuando.isNull()) {
            return Optional.of(PrimerHecho.ninguno());
        }
        try {
            return Optional.of(new PrimerHecho(Optional.of(OffsetDateTime.parse(cuando.asText()))));
        } catch (DateTimeParseException ilegible) {
            return Optional.empty();
        }
    }

    private Optional<JsonNode> pedir(
            ClienteConCircuito cliente, Function<RestClient, RestClient.RequestHeadersSpec<?>> peticion) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(cliente.ejecutar(rest -> peticion.apply(rest)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class)));
        } catch (HttpClientErrorException rechazo) {
            if (PASAJEROS.contains(rechazo.getStatusCode().value())) {
                return Optional.empty();
            }
            // Solo el codigo del contrato de errores: el resto del cuerpo ajeno no viaja a la bitacora (regla 90.2).
            var codigo = CODIGO.matcher(rechazo.getResponseBodyAsString());
            throw new HechosRechazados(
                    cliente == mayor ? "nucleo-financiero" : "aportes",
                    rechazo.getStatusCode().value(),
                    codigo.find()
                            ? codigo.group(1)
                            : "HTTP " + rechazo.getStatusCode().value());
        } catch (RuntimeException noSePudo) {
            return Optional.empty();
        }
    }

    /** La lectura de referencia del pacto de hechos: cualquier cosa fuera de forma es «no se pudo saber». */
    static Optional<List<Hecho>> leerHechos(JsonNode cuerpo, UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        if (!mismoPeriodo(cuerpo, grupoId, desde, hasta)
                || !cuerpo.path("hechos").isArray()) {
            return Optional.empty();
        }
        List<Hecho> hechos = new ArrayList<>();
        try {
            for (JsonNode h : cuerpo.path("hechos")) {
                if (!h.path("tipoEntidad").isTextual()
                        || !h.path("entidadId").isTextual()
                        || !h.path("ocurridoEn").isTextual()
                        || !h.path("campos").isObject()) {
                    return Optional.empty();
                }
                Map<String, String> campos = new LinkedHashMap<>();
                for (var campo : h.path("campos").properties()) {
                    if (!campo.getValue().isTextual()) {
                        return Optional.empty();
                    }
                    campos.put(campo.getKey(), campo.getValue().asText());
                }
                hechos.add(new Hecho(
                        h.path("tipoEntidad").asText(),
                        UUID.fromString(h.path("entidadId").asText()),
                        campos,
                        OffsetDateTime.parse(h.path("ocurridoEn").asText())));
            }
        } catch (IllegalArgumentException | DateTimeParseException ilegible) {
            return Optional.empty();
        }
        return Optional.of(hechos);
    }

    static Optional<Integer> leerExcepciones(
            JsonNode cuerpo, UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        var abiertas = cuerpo.path("abiertas");
        if (!mismoPeriodo(cuerpo, grupoId, desde, hasta) || !abiertas.isInt() || abiertas.asInt() < 0) {
            return Optional.empty();
        }
        return Optional.of(abiertas.asInt());
    }

    /** La respuesta es del grupo y del periodo preguntados: la de otro no se usa (un sello de otro grupo es un fraude). */
    private static boolean mismoPeriodo(JsonNode cuerpo, UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        try {
            return grupoId.toString().equals(cuerpo.path("grupoId").asText(null))
                    && cuerpo.path("desde").isTextual()
                    && cuerpo.path("hasta").isTextual()
                    && OffsetDateTime.parse(cuerpo.path("desde").asText())
                            .toInstant()
                            .equals(desde.toInstant())
                    && OffsetDateTime.parse(cuerpo.path("hasta").asText())
                            .toInstant()
                            .equals(hasta.toInstant());
        } catch (DateTimeParseException ilegible) {
            return false;
        }
    }
}
