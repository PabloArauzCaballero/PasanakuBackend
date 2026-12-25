package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.aportes.aplicacion.ComisionDePasanaku;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Le pide a `tarifas` la cotizacion de la comision de Pasanaku sobre una cuota (H3.S8.M3):
 * {@code POST /comisiones/cotizaciones} con {@code Idempotency-Key}. El productor real vive en `tarifas`
 * ({@code cotizarComision}, CU-30); aca solo se consume. NO se manda {@code descuento} ni segmento: la comision no admite
 * descuentos ni exenciones (D21): el contrato de `tarifas` 5.0.0 ya no tiene esos campos (el que venga recibe 400).
 *
 * <p>Con tiempo maximo y circuit breaker ({@link ClienteConCircuito}) y FALLO CERRADO: si `tarifas` no contesta, tiene el
 * circuito abierto, responde 4xx/5xx (sin tarifario, sin concepto, sin permiso) o el cuerpo no es el del contrato (campo
 * faltante, importe mal formado, moneda desconocida, total que no cuadra), el resultado es vacio y la orden no se emite:
 * para dinero no se inventa una comision ni se la omite sin saberlo. El token de quien pide viaja en la llamada.
 */
@Component
public class ComisionDePasanakuPorHttp implements ComisionDePasanaku {

    /** El hecho generador del catalogo de `tarifas` sobre el que se cobra la comision del aporte. */
    static final String HECHO_GENERADOR = "APORTE_ACREDITADO";

    /** La cotizacion queda referida al periodo de la cuota (ENUM del contrato de `tarifas`). */
    static final String REFERENCIA_TIPO = "PERIODO";

    private static final Logger BITACORA = LoggerFactory.getLogger(ComisionDePasanakuPorHttp.class);

    private final ClienteConCircuito tarifas;
    private final String codigoTarifario;

    @Autowired
    public ComisionDePasanakuPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.tarifas}") String url,
            @Value("${aportaya.comisiones.codigo-tarifario}") String codigoTarifario,
            ConfiguracionDeCircuito circuito) {
        this.tarifas = new ClienteConCircuito(constructor, url, "tarifas-comision", circuito);
        this.codigoTarifario = codigoTarifario;
    }

    /** Con los parametros del plan de resiliencia: la usan las pruebas del adaptador. */
    ComisionDePasanakuPorHttp(RestClient.Builder constructor, String url, String codigoTarifario) {
        this(constructor, url, codigoTarifario, ConfiguracionDeCircuito.porOmision());
    }

    /** Para pruebas y diagnostico: el estado del circuito hacia `tarifas`. */
    io.github.resilience4j.circuitbreaker.CircuitBreaker.State estadoDelCircuito() {
        return tarifas.estado();
    }

    @Override
    public Optional<Cotizacion> cotizar(Pedido pedido) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("codigoTarifario", codigoTarifario);
        cuerpo.put("hechoGenerador", HECHO_GENERADOR);
        cuerpo.put("referenciaTipo", REFERENCIA_TIPO);
        cuerpo.put("referenciaId", pedido.periodoId());
        cuerpo.put(
                "montoBase",
                new Importe(
                        pedido.cuota().monto().toPlainString(),
                        pedido.cuota().moneda().name()));
        cuerpo.put("grupoId", pedido.grupoId());
        String idempotencia = claveParaTarifas(pedido.clave());
        try {
            return pedir(cuerpo, idempotencia)
                    .filter(r -> r.esDe(pedido.cuota()))
                    .flatMap(r -> r.aCotizacion(pedido.cuota().moneda()));
        } catch (CotizacionEnProceso otroPedido) {
            throw otroPedido;
        } catch (RuntimeException noSePudo) {
            // 5xx o cuerpo ilegible: no se sabe, y quien pregunta no emite (denegar por omision).
            return Optional.empty();
        }
    }

    /** Como {@link ClienteConCircuito#pedir}, pero el 409 no se confunde con un no: es otro pedido igual, sin terminar. */
    private Optional<Respuesta> pedir(Map<String, Object> cuerpo, String idempotencia) {
        try {
            return Optional.ofNullable(tarifas.ejecutar(rest -> rest.post()
                    .uri("/comisiones/cotizaciones")
                    .headers(ClienteDeServicio::propagarElToken)
                    .header("Idempotency-Key", idempotencia)
                    .body(cuerpo)
                    .retrieve()
                    .body(Respuesta.class)));
        } catch (HttpClientErrorException.Conflict otroPedido) {
            throw new CotizacionEnProceso();
        } catch (HttpClientErrorException dijoQueNo) {
            // Solo el estado: ni el cuerpo ni lo que se pidio (regla 90.2.1).
            BITACORA.warn("tarifas no cotizo la comision: {}", dijoQueNo.getStatusCode());
            return Optional.empty();
        }
    }

    /**
     * El contrato de {@code tarifas} exige un UUID en {@code Idempotency-Key} y responde 400 (AP-VAL-02) a cualquier otra
     * cosa: con la clave en texto no se podia emitir ninguna orden. El UUID nace del MISMO texto (v3, RFC 9562 §5.3), asi
     * que el reintento manda la misma clave y recibe la misma cotizacion.
     */
    static String claveParaTarifas(String clave) {
        return UUID.nameUUIDFromBytes(clave.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** En orden fijo: {@code tarifas} resume los bytes del cuerpo, y con otro orden un reintento recibe 409. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonPropertyOrder({"monto", "moneda"})
    private record Importe(String monto, String moneda) {
        Dinero aDinero() {
            return Dinero.de(new BigDecimal(monto), Moneda.valueOf(moneda));
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Respuesta(
            UUID cotizacionId,
            Importe montoBase,
            Importe montoComision,
            Importe montoImpuesto,
            Importe montoTotal,
            String validaHasta) {

        /** La comision de otro importe no es la de esta cuota. Un `tarifas` anterior a 5.3.0 no informa la base. */
        boolean esDe(Dinero cuota) {
            return montoBase == null || montoBase.aDinero().equals(cuota);
        }

        /** Vacio ante cualquier campo que el contrato exige y no vino, o una moneda distinta de la de la cuota. */
        Optional<Cotizacion> aCotizacion(Moneda monedaDeLaCuota) {
            if (cotizacionId == null
                    || montoComision == null
                    || montoImpuesto == null
                    || montoTotal == null
                    || validaHasta == null) {
                return Optional.empty();
            }
            try {
                var comision = montoComision.aDinero();
                if (comision.moneda() != monedaDeLaCuota) {
                    // La comision se cobra en la moneda del QR: no se mezcla ni se convierte aca.
                    return Optional.empty();
                }
                return Optional.of(new Cotizacion(
                        cotizacionId,
                        comision,
                        montoImpuesto.aDinero(),
                        montoTotal.aDinero(),
                        OffsetDateTime.parse(validaHasta)));
            } catch (RuntimeException ilegible) {
                return Optional.empty();
            }
        }
    }
}
