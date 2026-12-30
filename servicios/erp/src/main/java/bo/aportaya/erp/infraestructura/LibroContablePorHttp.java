package bo.aportaya.erp.infraestructura;

import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * El libro contable preguntado a {@code nucleo-financiero} por su contrato ({@code consultarSaldosDelPeriodo},
 * {@code consultarCuentasContables}, H4.S5.M1) en vez de sumar su base (regla 98.1.1). Viajan agregados: el debe y el
 * haber por moneda y un saldo por cuenta, no las filas del periodo.
 *
 * <p>Con la identidad de SERVICIO de erp ({@code SERVICIO_ERP}, ADR-024), nunca con el token de la sesion (regla 98.6).
 * Tiempo maximo y circuit breaker ({@link ClienteConCircuito}); sin reintento: cerrar o generar se reintenta entero.
 *
 * <p>FALLBACK declarado (falla CERRADO): sin credencial, red caida, timeout, circuito abierto, cualquier 4xx o 5xx,
 * cuerpo ilegible, importe mal formado o sin moneda valida, o la respuesta de OTRO periodo → vacio, y {@code erp} no
 * cierra el periodo ni genera el estado. Nunca se supone «el periodo no tiene asientos» porque el dueno no contesto.
 */
@Component
public class LibroContablePorHttp implements LibroContable {

    private static final Pattern IMPORTE = Pattern.compile("^-?\\d+\\.\\d{2}$");
    private static final Set<String> MONEDAS = Set.of("BOB", "USD");

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;

    @Autowired
    public LibroContablePorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDelNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this.cliente = new ClienteConCircuito(constructor, urlDelNucleo, "nucleo-financiero", circuito);
        this.servicio = servicio;
    }

    /** Con los parametros del plan de resiliencia y una credencial a medida: la usan las pruebas del adaptador. */
    LibroContablePorHttp(RestClient.Builder constructor, String urlDelNucleo, CredencialDeServicio servicio) {
        this(constructor, urlDelNucleo, ConfiguracionDeCircuito.porOmision(), servicio);
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia {@code nucleo-financiero}. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return cliente.estado();
    }

    @Override
    public Optional<SaldosDelPeriodo> saldosDelPeriodo(UUID periodoId) {
        return pedir(rest -> rest.get().uri("/contabilidad/periodos/{id}/saldos-del-libro", periodoId))
                .flatMap(cuerpo -> leerSaldos(cuerpo, periodoId));
    }

    @Override
    public Optional<Map<UUID, Boolean>> cuentasDeMovimiento(Collection<UUID> cuentaIds) {
        if (cuentaIds.isEmpty()) {
            return Optional.of(Map.of());
        }
        String ids = cuentaIds.stream().distinct().map(UUID::toString).collect(Collectors.joining(","));
        return pedir(rest -> rest.get().uri(u -> u.path("/contabilidad/cuentas-contables")
                        .queryParam("ids", ids)
                        .build()))
                .flatMap(LibroContablePorHttp::leerCuentas);
    }

    @Override
    public Optional<List<CuentaDeGasto>> cuentasDeGasto(String moneda) {
        return pedir(rest -> rest.get().uri(u -> u.path("/contabilidad/cuentas-de-gasto")
                        .queryParam("moneda", moneda)
                        .build()))
                .flatMap(LibroContablePorHttp::leerCuentasDeGasto);
    }

    @Override
    public Optional<BancoPropio> bancoPropio(String moneda, java.time.LocalDate desde, java.time.LocalDate hasta) {
        return pedir(rest -> rest.get().uri(u -> u.path("/contabilidad/banco-propio")
                        .queryParam("moneda", moneda)
                        .queryParam("desde", desde)
                        .queryParam("hasta", hasta)
                        .build()))
                .flatMap(cuerpo -> leerBanco(cuerpo, moneda));
    }

    /** Fuera de forma o en otra moneda es «no se pudo saber». */
    static Optional<BancoPropio> leerBanco(JsonNode cuerpo, String moneda) {
        var inicial = dinero(cuerpo.path("saldoInicial")).filter(i -> i.moneda().equals(moneda));
        var fin = dinero(cuerpo.path("saldoFinal")).filter(i -> i.moneda().equals(moneda));
        if (inicial.isEmpty()
                || fin.isEmpty()
                || !cuerpo.path("movimientos").isArray()
                || !cuerpo.path("meses").isArray()) {
            return Optional.empty();
        }
        List<MovimientoDelBanco> movimientos = new ArrayList<>();
        try {
            for (JsonNode m : cuerpo.path("movimientos")) {
                var debe = dinero(m.path("debe")).filter(i -> i.moneda().equals(moneda));
                var haber = dinero(m.path("haber")).filter(i -> i.moneda().equals(moneda));
                if (debe.isEmpty() || haber.isEmpty()) {
                    return Optional.empty();
                }
                movimientos.add(new MovimientoDelBanco(
                        UUID.fromString(m.path("asientoId").asText()),
                        java.time.LocalDate.parse(m.path("fecha").asText()),
                        debe.get().monto(),
                        haber.get().monto()));
            }
        } catch (IllegalArgumentException | java.time.format.DateTimeParseException fueraDeForma) {
            return Optional.empty();
        }
        List<bo.aportaya.erp.dominio.FlujoDeCaja.Realizado> meses = new ArrayList<>();
        for (JsonNode s : cuerpo.path("meses")) {
            var debe = dinero(s.path("debe")).filter(i -> i.moneda().equals(moneda));
            var haber = dinero(s.path("haber")).filter(i -> i.moneda().equals(moneda));
            if (debe.isEmpty() || haber.isEmpty() || !s.path("mes").asText().matches("\\d{4}-(0[1-9]|1[0-2])")) {
                return Optional.empty();
            }
            meses.add(new bo.aportaya.erp.dominio.FlujoDeCaja.Realizado(
                    java.time.YearMonth.parse(s.path("mes").asText()),
                    debe.get().monto(),
                    haber.get().monto()));
        }
        return Optional.of(new BancoPropio(
                inicial.get().monto(),
                fin.get().monto(),
                movimientos,
                cuerpo.path("truncado").asBoolean(true),
                meses));
    }

    private Optional<JsonNode> pedir(Function<RestClient, RestClient.RequestHeadersSpec<?>> peticion) {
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

    /** La lectura de referencia del contrato de saldos: cualquier cosa fuera de forma es «no se pudo saber». */
    static Optional<SaldosDelPeriodo> leerSaldos(JsonNode cuerpo, UUID periodoId) {
        if (!periodoId.toString().equals(cuerpo.path("periodoId").asText(null))
                || !cuerpo.path("totales").isArray()
                || !cuerpo.path("saldos").isArray()) {
            return Optional.empty();
        }
        List<Total> totales = new ArrayList<>();
        for (JsonNode t : cuerpo.path("totales")) {
            var debe = dinero(t.path("debe"));
            var haber = dinero(t.path("haber"));
            if (debe.isEmpty()
                    || haber.isEmpty()
                    || !debe.get().moneda().equals(haber.get().moneda())) {
                return Optional.empty();
            }
            totales.add(new Total(
                    debe.get().moneda(), debe.get().monto(), haber.get().monto()));
        }
        List<SaldoDeCuenta> saldos = new ArrayList<>();
        for (JsonNode s : cuerpo.path("saldos")) {
            var saldo = dinero(s.path("saldo"));
            if (saldo.isEmpty()
                    || !s.path("codigo").isTextual()
                    || !s.path("tipo").isTextual()) {
                return Optional.empty();
            }
            saldos.add(new SaldoDeCuenta(
                    s.path("codigo").asText(),
                    s.path("tipo").asText(),
                    saldo.get().moneda(),
                    saldo.get().monto()));
        }
        return Optional.of(new SaldosDelPeriodo(totales, saldos));
    }

    static Optional<Map<UUID, Boolean>> leerCuentas(JsonNode cuerpo) {
        if (!cuerpo.path("cuentas").isArray()) {
            return Optional.empty();
        }
        Map<UUID, Boolean> cuentas = new LinkedHashMap<>();
        for (JsonNode c : cuerpo.path("cuentas")) {
            if (!c.path("esCuentaDeMovimiento").isBoolean()) {
                return Optional.empty();
            }
            try {
                cuentas.put(
                        UUID.fromString(c.path("id").asText()),
                        c.path("esCuentaDeMovimiento").asBoolean());
            } catch (IllegalArgumentException noEsUuid) {
                return Optional.empty();
            }
        }
        return Optional.of(cuentas);
    }

    static Optional<List<CuentaDeGasto>> leerCuentasDeGasto(JsonNode cuerpo) {
        if (!cuerpo.path("cuentas").isArray()) {
            return Optional.empty();
        }
        List<CuentaDeGasto> cuentas = new ArrayList<>();
        for (JsonNode c : cuerpo.path("cuentas")) {
            if (c.path("codigo").asText("").isBlank()
                    || c.path("nombre").asText("").isBlank()) {
                return Optional.empty();
            }
            try {
                cuentas.add(new CuentaDeGasto(
                        UUID.fromString(c.path("id").asText()),
                        c.path("codigo").asText(),
                        c.path("nombre").asText()));
            } catch (IllegalArgumentException noEsUuid) {
                return Optional.empty();
            }
        }
        return Optional.of(cuentas);
    }

    private record Importe(BigDecimal monto, String moneda) {}

    private static Optional<Importe> dinero(JsonNode nodo) {
        if (!nodo.path("monto").isTextual()
                || !IMPORTE.matcher(nodo.path("monto").asText()).matches()
                || !MONEDAS.contains(nodo.path("moneda").asText(""))) {
            return Optional.empty();
        }
        return Optional.of(new Importe(
                new BigDecimal(nodo.path("monto").asText()), nodo.path("moneda").asText()));
    }
}
