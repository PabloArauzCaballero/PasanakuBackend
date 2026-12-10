package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.transparencia.dominio.RachaDePuntualidad.Periodo;
import bo.aportaya.transparencia.dominio.puertos.PeriodosDelCiclo;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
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
 * H3.S7.M3 · el adaptador real de {@link PeriodosDelCiclo}: la puntualidad de cada cuota se le pregunta a {@code aportes}
 * ({@code consultarPuntualidadDelGrupo}) y en que quedo cada atraso a {@code garantia} ({@code consultarAtrasosDelGrupo},
 * el expediente con su debido proceso), nunca a sus esquemas (regla 98.1.1). Dos saltos paralelos desde transparencia,
 * ninguno encadenado (regla 98.2.5). Pactos: {@code transparencia-aportes-puntualidad-del-grupo} y
 * {@code transparencia-garantia-atrasos-del-grupo}.
 *
 * <p>Con la identidad de SERVICIO de transparencia ({@code SERVICIO_TRANSPARENCIA}, ADR-024), nunca con el token de una
 * sesion (regla 98.6). Tiempo maximo (el global de la plataforma) y circuit breaker por dueno ({@link ClienteConCircuito});
 * sin reintento propio: quien consume el evento reintenta el mensaje entero.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, 4xx o 5xx, cuerpo ilegible,
 * una respuesta de OTRO grupo o un valor fuera del contrato → {@link Optional#empty()}, y {@code OtorgarGrupoPerfecto} no
 * otorga ni descarta nada (503 reintentable). Nunca se supone «todos puntuales» porque el dueno no contesto.
 *
 * <p>Traduccion a {@link Periodo}: cuota puntual → {@code PUNTUAL}; cuota no puntual segun el expediente de garantia:
 * {@code EN_PROCESO} → {@code ATRASO_EN_PROCESO}, {@code A_FAVOR_DE_LA_PERSONA} → {@code ATRASO_RECUPERADO},
 * {@code FIRME} y {@code CERRADO_CON_ATRASO} → {@code ATRASO_FIRME}. <b>Supuesto T1 (a confirmar con Pablo):</b> una cuota
 * no puntual SIN expediente se trata como {@code ATRASO_FIRME}: el logro exige puntualidad real, y no hay proceso que
 * esperar. <b>Supuesto C1:</b> el modelo no tiene numero de ciclo (un grupo corre un ciclo); un ciclo distinto de 1 es un
 * ciclo que los duenos no conocen y se responde «no cerrado».
 */
@Component
public class PeriodosDelCicloPorHttp implements PeriodosDelCiclo {

    static final int UNICO_CICLO = 1;

    private final ClienteConCircuito aportes;
    private final ClienteConCircuito garantia;
    private final CredencialDeServicio servicio;

    @Autowired
    public PeriodosDelCicloPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            @Value("${aportaya.servicios.garantia}") String urlDeGarantia,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.aportes = new ClienteConCircuito(constructor, urlDeAportes, "aportes", circuito);
        this.garantia = new ClienteConCircuito(constructor, urlDeGarantia, "garantia", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado de los circuitos hacia los dos duenos. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDeAportes() {
        return aportes.estado();
    }

    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDeGarantia() {
        return garantia.estado();
    }

    @Override
    public Optional<Ciclo> de(UUID grupoId, int ciclo) {
        if (ciclo != UNICO_CICLO) {
            // Supuesto C1: los duenos solo conocen el ciclo del grupo; otro numero es un ciclo que no existe todavia.
            return Optional.of(new Ciclo(false, Map.of()));
        }
        var puntualidad = pedir(aportes, rest -> rest.get()
                        .uri(u -> u.path("/aportes/grupos/{grupoId}/puntualidad-por-participante")
                                .build(grupoId)))
                .flatMap(cuerpo -> leerPuntualidad(cuerpo, grupoId));
        if (puntualidad.isEmpty()) {
            return Optional.empty();
        }
        var atrasos = pedir(garantia, rest -> rest.get().uri(u -> u.path("/incumplimientos/grupos/{grupoId}/atrasos")
                        .build(grupoId)))
                .flatMap(cuerpo -> leerAtrasos(cuerpo, grupoId));
        return atrasos.map(a -> unir(puntualidad.get(), a));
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

    private record Cuota(UUID obligacionId, boolean puntual) {}

    private record Puntualidad(boolean resueltas, Map<UUID, List<Cuota>> porPersona) {}

    /** La lectura de referencia del pacto de aportes: cualquier cosa fuera de forma es «no se pudo saber». */
    private static Optional<Puntualidad> leerPuntualidad(JsonNode cuerpo, UUID grupoId) {
        if (!esDelGrupo(cuerpo, grupoId)
                || !cuerpo.path("resueltas").isBoolean()
                || !cuerpo.path("participantes").isArray()) {
            return Optional.empty();
        }
        Map<UUID, List<Cuota>> porPersona = new LinkedHashMap<>();
        try {
            for (JsonNode p : cuerpo.path("participantes")) {
                if (!p.path("participanteId").isTextual() || !p.path("cuotas").isArray()) {
                    return Optional.empty();
                }
                UUID participante = UUID.fromString(p.path("participanteId").asText());
                List<Cuota> cuotas = new ArrayList<>();
                for (JsonNode c : p.path("cuotas")) {
                    if (!c.path("obligacionId").isTextual()
                            || !c.path("vencimiento").isTextual()
                            || !c.path("puntual").isBoolean()) {
                        return Optional.empty();
                    }
                    LocalDate.parse(c.path("vencimiento").asText());
                    cuotas.add(new Cuota(
                            UUID.fromString(c.path("obligacionId").asText()),
                            c.path("puntual").asBoolean()));
                }
                if (porPersona.put(participante, cuotas) != null) {
                    return Optional.empty(); // un participante repetido no es una respuesta fiable
                }
            }
        } catch (IllegalArgumentException | DateTimeParseException ilegible) {
            return Optional.empty();
        }
        return Optional.of(new Puntualidad(cuerpo.path("resueltas").asBoolean(), porPersona));
    }

    private static Optional<Map<UUID, Periodo>> leerAtrasos(JsonNode cuerpo, UUID grupoId) {
        if (!esDelGrupo(cuerpo, grupoId) || !cuerpo.path("atrasos").isArray()) {
            return Optional.empty();
        }
        Map<UUID, Periodo> porObligacion = new HashMap<>();
        try {
            for (JsonNode a : cuerpo.path("atrasos")) {
                if (!a.path("obligacionId").isTextual() || !a.path("resolucion").isTextual()) {
                    return Optional.empty();
                }
                Periodo periodo =
                        switch (a.path("resolucion").asText()) {
                            case "EN_PROCESO" -> Periodo.ATRASO_EN_PROCESO;
                            case "A_FAVOR_DE_LA_PERSONA" -> Periodo.ATRASO_RECUPERADO;
                            case "FIRME", "CERRADO_CON_ATRASO" -> Periodo.ATRASO_FIRME;
                            default -> null;
                        };
                if (periodo == null) {
                    return Optional.empty(); // una resolucion que el contrato no conoce nunca se toma como buena
                }
                porObligacion.put(UUID.fromString(a.path("obligacionId").asText()), periodo);
            }
        } catch (IllegalArgumentException ilegible) {
            return Optional.empty();
        }
        return Optional.of(porObligacion);
    }

    private static Ciclo unir(Puntualidad puntualidad, Map<UUID, Periodo> atrasos) {
        Map<UUID, List<Periodo>> periodos = new LinkedHashMap<>();
        puntualidad
                .porPersona()
                .forEach((persona, cuotas) -> periodos.put(
                        persona,
                        cuotas.stream()
                                .map(c -> c.puntual()
                                        ? Periodo.PUNTUAL
                                        : atrasos.getOrDefault(c.obligacionId(), Periodo.ATRASO_FIRME))
                                .toList()));
        return new Ciclo(puntualidad.resueltas(), periodos);
    }

    /** La respuesta es del grupo preguntado: la de otro no se usa (otorgar un logro con hechos de otro grupo es un fraude). */
    private static boolean esDelGrupo(JsonNode cuerpo, UUID grupoId) {
        return grupoId.toString().equals(cuerpo.path("grupoId").asText(null));
    }
}
