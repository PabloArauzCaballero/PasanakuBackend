package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.CuadreDeDisolucion.Posicion;
import bo.aportaya.garantia.dominio.puertos.AportadoPorParticipante;
import bo.aportaya.garantia.dominio.puertos.CifrasDeLosDuenos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Las cifras de disolucion de un grupo, preguntadas a sus TRES duenos por contrato (CU-67, dec8, decision de Pablo
 * 2026-12-10; regla 98.1.1): lo APORTADO por participante a {@code aportes} (aportes cobrados y confirmados, sin
 * recargos ni cobertura del fondo, D24), lo RECIBIDO por participante a {@code entregas} (entrega neta, D23) y la MASA
 * a {@code nucleo-financiero} (suma del mayor, regla 91.1.5; nunca el saldo de la billetera). Tres saltos desde garantia
 * hacia cada dueno, ninguno encadenado (regla 98.2.5). Pactos {@code garantia-aportes-aportado-del-grupo},
 * {@code garantia-entregas-recibido-del-grupo} y {@code garantia-nucleo-financiero-masa-del-grupo}.
 *
 * <p>Con la identidad de SERVICIO de garantia ({@code SERVICIO_GARANTIA}, ADR-024), nunca con el token de una sesion
 * (regla 98.6). Tiempo maximo y circuit breaker por dueno ({@link ClienteConCircuito}); sin reintento: disolver se
 * reintenta entero (es una lectura).
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, cualquier 4xx o 5xx,
 * cuerpo ilegible, la respuesta de OTRO grupo, un total que no es la suma de sus participantes, un participante repetido,
 * un importe negativo, mas de una moneda con actividad (no se suman monedas distintas, regla 91.1.2) o una moneda sin masa
 * → vacio, y quien disuelve responde 503 sin calcular ni guardar nada. Un dueno que informa «cero» es una respuesta
 * VALIDA; un dueno que no contesta nunca se lee como cero.
 *
 * <p>Posicion de cada participante = aportado − recibido, SIN prelacion especial (decision de Pablo; si Contabilidad pide
 * otra se cambia despues). No hay division: el reparto es exacto por participante y no queda residuo.
 */
@Component
public class CifrasDeLosDuenosPorHttp implements CifrasDeLosDuenos, AportadoPorParticipante {

    private static final Logger LOG = LoggerFactory.getLogger(CifrasDeLosDuenosPorHttp.class);

    private final ClienteConCircuito aportes;
    private final ClienteConCircuito entregas;
    private final ClienteConCircuito mayor;
    private final CredencialDeServicio servicio;

    @Autowired
    public CifrasDeLosDuenosPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.aportes}") String urlDeAportes,
            @Value("${aportaya.servicios.entregas}") String urlDeEntregas,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.aportes = new ClienteConCircuito(constructor, urlDeAportes, "aportes", circuito);
        this.entregas = new ClienteConCircuito(constructor, urlDeEntregas, "entregas", circuito);
        this.mayor = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero", circuito);
        this.servicio = servicio;
    }

    /** Para pruebas y diagnostico: el estado de los circuitos hacia los tres duenos. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDeAportes() {
        return aportes.estado();
    }

    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDeEntregas() {
        return entregas.estado();
    }

    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuitoDelMayor() {
        return mayor.estado();
    }

    @Override
    public Optional<CifrasDelGrupo> de(UUID grupoId) {
        var aportado = pedir(aportes, "/aportes/grupos/{grupoId}/aportado-por-participante", grupoId)
                .flatMap(c -> leerBloques(c, grupoId, "aportado"));
        if (aportado.isEmpty()) {
            return Optional.empty();
        }
        var recibido = pedir(entregas, "/entregas/grupos/{grupoId}/recibido-por-participante", grupoId)
                .flatMap(c -> leerBloques(c, grupoId, "recibido"));
        if (recibido.isEmpty()) {
            return Optional.empty();
        }
        var masa = pedir(mayor, "/contabilidad/grupos/{grupoId}/masa", grupoId).flatMap(c -> leerMasa(c, grupoId));
        if (masa.isEmpty()) {
            return Optional.empty();
        }
        return componer(aportado.get(), recibido.get(), masa.get());
    }

    @Override
    public Optional<Map<UUID, BigDecimal>> delGrupo(UUID grupoId, Moneda moneda) {
        return pedir(aportes, "/aportes/grupos/{grupoId}/aportado-por-participante", grupoId)
                .flatMap(c -> leerBloques(c, grupoId, "aportado"))
                .map(bloques -> bloques.containsKey(moneda)
                        ? bloques.get(moneda).porParticipante()
                        : Map.<UUID, BigDecimal>of());
    }

    private Optional<JsonNode> pedir(ClienteConCircuito cliente, String ruta, UUID grupoId) {
        var token = servicio.vigente();
        if (token.isEmpty()) {
            LOG.warn("cifras de disolucion: garantia no tiene credencial de servicio vigente para {}", ruta);
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(cliente.ejecutar(rest -> rest.get()
                    .uri(ruta, grupoId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                    .retrieve()
                    .body(JsonNode.class)));
        } catch (RuntimeException noSePudo) {
            // Falla cerrado, pero no en silencio: sin esto un 403 permanente se lee como «reintenta en unos segundos».
            String estado = noSePudo instanceof RestClientResponseException r
                    ? Integer.toString(r.getStatusCode().value())
                    : noSePudo.getClass().getSimpleName();
            LOG.warn("cifras de disolucion: el dueno de {} no respondio ({})", ruta, estado);
            return Optional.empty();
        }
    }

    /** Un bloque de cifras de UNA moneda: total y cifra por participante. */
    record Bloque(BigDecimal total, Map<UUID, BigDecimal> porParticipante) {}

    /** Lectura de referencia de los pactos de aportado y recibido: cualquier cosa fuera de forma es «no se pudo saber». */
    static Optional<Map<Moneda, Bloque>> leerBloques(JsonNode cuerpo, UUID grupoId, String campo) {
        if (!grupoId.toString().equals(cuerpo.path("grupoId").asText(null))
                || !cuerpo.path("porMoneda").isArray()) {
            return Optional.empty();
        }
        Map<Moneda, Bloque> bloques = new LinkedHashMap<>();
        try {
            for (JsonNode b : cuerpo.path("porMoneda")) {
                if (!b.path("moneda").isTextual()
                        || !b.path("total").isTextual()
                        || !b.path("porParticipante").isArray()) {
                    return Optional.empty();
                }
                Moneda moneda = Moneda.valueOf(b.path("moneda").asText());
                Map<UUID, BigDecimal> filas = new LinkedHashMap<>();
                BigDecimal suma = BigDecimal.ZERO;
                for (JsonNode f : b.path("porParticipante")) {
                    if (!f.path("participanteId").isTextual() || !f.path(campo).isTextual()) {
                        return Optional.empty();
                    }
                    BigDecimal monto = importe(f.path(campo).asText());
                    if (filas.put(UUID.fromString(f.path("participanteId").asText()), monto) != null) {
                        return Optional.empty(); // un participante dos veces: no se sabe cual vale
                    }
                    suma = suma.add(monto);
                }
                BigDecimal total = importe(b.path("total").asText());
                if (total.compareTo(suma) != 0 || bloques.put(moneda, new Bloque(total, filas)) != null) {
                    return Optional.empty(); // un total que no es la suma de lo suyo, o la moneda repetida
                }
            }
        } catch (IllegalArgumentException ilegible) {
            return Optional.empty();
        }
        return Optional.of(bloques);
    }

    static Optional<Map<Moneda, BigDecimal>> leerMasa(JsonNode cuerpo, UUID grupoId) {
        if (!grupoId.toString().equals(cuerpo.path("grupoId").asText(null))
                || !cuerpo.path("porMoneda").isArray()) {
            return Optional.empty();
        }
        Map<Moneda, BigDecimal> masas = new LinkedHashMap<>();
        try {
            for (JsonNode b : cuerpo.path("porMoneda")) {
                if (!b.path("moneda").isTextual() || !b.path("masa").isTextual()) {
                    return Optional.empty();
                }
                BigDecimal masa = new BigDecimal(b.path("masa").asText());
                if (masa.signum() < 0 || masa.scale() != 2) {
                    return Optional.empty(); // una masa negativa es un mayor incoherente, no una masa
                }
                if (masas.put(Moneda.valueOf(b.path("moneda").asText()), masa) != null) {
                    return Optional.empty();
                }
            }
        } catch (IllegalArgumentException ilegible) {
            return Optional.empty();
        }
        return Optional.of(masas);
    }

    private static BigDecimal importe(String texto) {
        BigDecimal monto = new BigDecimal(texto);
        if (monto.signum() < 0 || monto.scale() != 2) {
            throw new IllegalArgumentException("importe fuera del contrato");
        }
        return monto;
    }

    /** Une las tres respuestas en las cifras del grupo; vacio si no se puede afirmar UNA moneda con su masa. */
    static Optional<CifrasDelGrupo> componer(
            Map<Moneda, Bloque> aportado, Map<Moneda, Bloque> recibido, Map<Moneda, BigDecimal> masas) {
        var conActividad = new java.util.LinkedHashSet<Moneda>();
        aportado.entrySet().stream()
                .filter(e -> !e.getValue().porParticipante().isEmpty())
                .forEach(e -> conActividad.add(e.getKey()));
        recibido.entrySet().stream()
                .filter(e -> !e.getValue().porParticipante().isEmpty())
                .forEach(e -> conActividad.add(e.getKey()));
        Moneda moneda;
        if (conActividad.size() == 1) {
            moneda = conActividad.iterator().next();
        } else if (conActividad.isEmpty() && masas.size() == 1) {
            moneda = masas.keySet().iterator().next();
        } else {
            return Optional.empty(); // varias monedas (no se suman) o ninguna que decida
        }
        if (!masas.containsKey(moneda)) {
            return Optional.empty(); // sin masa del mayor en esa moneda no se calcula nada
        }
        var a = aportado.getOrDefault(moneda, new Bloque(BigDecimal.ZERO.setScale(2), Map.of()));
        var r = recibido.getOrDefault(moneda, new Bloque(BigDecimal.ZERO.setScale(2), Map.of()));
        var ids = new java.util.TreeSet<UUID>(a.porParticipante().keySet());
        ids.addAll(r.porParticipante().keySet());
        List<Posicion> posiciones = new ArrayList<>();
        for (UUID id : ids) {
            posiciones.add(new Posicion(
                    id,
                    Dinero.de(a.porParticipante().getOrDefault(id, BigDecimal.ZERO.setScale(2)), moneda),
                    Dinero.de(r.porParticipante().getOrDefault(id, BigDecimal.ZERO.setScale(2)), moneda)));
        }
        return Optional.of(new CifrasDelGrupo(
                Dinero.de(a.total(), moneda),
                Dinero.de(r.total(), moneda),
                Dinero.de(masas.get(moneda), moneda),
                posiciones));
    }
}
