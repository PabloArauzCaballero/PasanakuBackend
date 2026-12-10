package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import bo.aportaya.transparencia.dominio.puertos.HechosDelMayor;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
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
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, cualquier 4xx o 5xx, cuerpo
 * ilegible, un hecho mal formado o la respuesta de OTRO grupo o periodo → vacio, y CU-72 no sella. Un grupo sin hechos
 * es una respuesta VALIDA (lista vacia): quien sella decide que un bloque vacio no se firma. Nunca se supone «no hubo
 * nada» ni «no hay excepciones» porque el dueno no contesto.
 */
@Component
public class HechosDelMayorPorHttp implements HechosDelMayor {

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
