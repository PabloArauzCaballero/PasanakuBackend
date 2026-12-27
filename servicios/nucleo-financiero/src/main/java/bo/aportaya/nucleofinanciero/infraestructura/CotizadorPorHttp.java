package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Le pregunta el precio a {@code tarifas}, por su contrato.
 *
 * <p>Cotizar **deja la cotizacion escrita**, y eso es deliberado: R-TAR-02 dice que lo
 * que se cotiza es lo que se cobra, asi que la operacion que se autoriza despues queda
 * atada a un precio que alguien puede volver a mirar.
 *
 * <p>Gratis es lo que el tarifario dice que es gratis: un concepto que cotiza cero. Si a la operacion le falta su concepto
 * ({@code AP-CU30-01}) no hay precio. Eso, y cualquier otra respuesta —incluida la ausencia de respuesta—, se traduce a
 * vacio, y quien pregunta rechaza.
 *
 * <p><b>H4.S2.M4 — cliente resiliente.</b> Los tiempos de conexion/lectura ya estan
 * acotados globalmente (`ConfiguracionDeClientes`, `comun-web`); lo que faltaba era
 * QUE HACER cuando ese tiempo se agota mas de una vez seguida: reintentar un par de
 * veces con espera creciente (`@Retry`), y despues de varios fallos SEGUIDOS dejar de
 * insistir por un rato (`@CircuitBreaker`) — un `tarifas` caido no puede convertirse en
 * cientos de retiros colgados esperando cada uno su propio timeout de 1s+lectura. La
 * excepcion de transporte (todo lo que NO es una respuesta de negocio) ahora
 * se deja propagar hasta las anotaciones en vez de tragarse adentro del método — sin
 * eso, resilience4j nunca ve una falla y el circuito nunca se abre. El resultado hacia
 * quien llama no cambia: {@link #costoDeFallback} devuelve el mismo {@code Optional
 * .empty()} que el catch original.
 *
 * <p>El {@code referenciaTipo} que viaja es uno de los que el contrato de {@code tarifas}
 * admite ({@code ENTREGA_FONDO, ORDEN_RECARGA, ORDEN_RETIRO, PAGO, PERIODO,
 * TRANSACCION_BILLETERA}). Mandar un valor fuera de esa lista hace que {@code tarifas} rechace
 * la cotizacion, y quien pregunta rechazaba entonces TODA recarga y TODO retiro.
 */
@Component
public class CotizadorPorHttp implements CotizadorDeComision {

    private static final Logger BITACORA = LoggerFactory.getLogger(CotizadorPorHttp.class);

    private static final String SIN_CONCEPTO = "AP-CU30-01";
    private static final String EN_PROCESO = "AP-CU00-02";
    private static final Duration ESPERA_POR_LA_IGUAL = Duration.ofSeconds(2);

    private final RestClient rest;
    private final String codigoTarifario;

    public CotizadorPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.tarifas}") String urlDeTarifas,
            @Value("${aportaya.tarifas.codigo-tarifario}") String codigoTarifario,
            @Value("${aportaya.tarifas.timeout:PT3S}") Duration timeout) {
        // Toda llamada saliente tiene tiempo maximo: sin el, un tarifas lento cuelga el hilo de quien opera.
        var fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        fabrica.setReadTimeout(timeout);
        this.rest = constructor.requestFactory(fabrica).baseUrl(urlDeTarifas).build();
        this.codigoTarifario = codigoTarifario;
    }

    // El fallback vive SOLO en @Retry, no en @CircuitBreaker: si los dos declaran
    // fallbackMethod, el aspecto mas interno de los dos resuelve la excepcion ANTES
    // de que el otro llegue a verla — con @CircuitBreaker como el mas interno (el
    // orden real, no el textual, se confirmo corriendo esto: sin este ajuste
    // reintentaba una sola vez, no tres), su propio fallback devolvia
    // Optional.empty() al primer 503 y @Retry nunca se enteraba de que algo habia
    // fallado. Un solo fallback, en el aspecto mas EXTERNO, evita la ambiguedad.
    //
    // Sin catch generico de RuntimeException: un timeout o un error de conexion se
    // propaga tal cual, para que @Retry lo reintente y @CircuitBreaker lo cuente.
    @Override
    @Retry(name = "cotizador", fallbackMethod = "costoDeFallback")
    @CircuitBreaker(name = "cotizador")
    public Optional<Dinero> costoDe(
            String hechoGenerador, UUID referenciaId, Dinero montoBase, String claveIdempotencia) {
        var moneda = montoBase.moneda();
        try {
            return Optional.of(pedirEsperandoLaIgual(hechoGenerador, referenciaId, montoBase, claveIdempotencia)
                    .map(r -> Dinero.de(new BigDecimal(r.montoTotal().monto()), moneda))
                    .orElseGet(() -> Dinero.cero(moneda)));
        } catch (SinTarifa falta) {
            // tarifas contesto: reintentar no sirve, y contarlo como caida abriria el circuito para lo demas.
            return Optional.empty();
        }
    }

    /**
     * La cotizacion completa para mostrarla antes de operar. A diferencia de {@code costoDe}
     * (que alimenta la reserva del retiro y vive bajo {@code @Retry}/{@code @CircuitBreaker}), esta
     * consulta no deja que una falla de transporte escape: «no se pudo saber» es vacio y quien
     * pregunta rechaza. Una respuesta incompleta (sin comision o impuesto) tambien es vacio: no se
     * le muestra a nadie un desglose inventado.
     */
    @Override
    public Optional<Cotizacion> cotizar(
            String hechoGenerador, UUID referenciaId, Dinero montoBase, String claveIdempotencia) {
        try {
            return Optional.of(pedirEsperandoLaIgual(hechoGenerador, referenciaId, montoBase, claveIdempotencia)
                    .map(r -> aCotizacion(r, montoBase))
                    .orElseGet(() -> gratuita(montoBase)));
        } catch (RuntimeException noSePudoSaber) {
            return Optional.empty();
        }
    }

    /**
     * Dos envios simultaneos de la MISMA operacion cotizan con la misma clave, y {@code tarifas} contesta 409 AP-CU00-02
     * («en proceso») al segundo. No es una falla ni un rechazo: se espera un poco y se vuelve a preguntar, y entonces
     * responde lo mismo que al primero. Con tope: pasado el tiempo maximo, el 409 se propaga y quien pregunta rechaza.
     */
    private Optional<Respuesta> pedirEsperandoLaIgual(
            String hechoGenerador, UUID referenciaId, Dinero montoBase, String claveIdempotencia) {
        long limite = System.nanoTime() + ESPERA_POR_LA_IGUAL.toNanos();
        while (true) {
            try {
                return pedir(hechoGenerador, referenciaId, montoBase, claveIdempotencia);
            } catch (RestClientResponseException respondio) {
                if (!esEnProceso(respondio) || System.nanoTime() >= limite) {
                    throw respondio;
                }
                // Con azar: si todos vuelven a la vez, vuelven a chocar.
                LockSupport.parkNanos(
                        Duration.ofMillis(ThreadLocalRandom.current().nextLong(20, 120))
                                .toNanos());
            }
        }
    }

    private static boolean esEnProceso(RestClientResponseException respondio) {
        return respondio.getStatusCode().value() == 409
                && respondio.getResponseBodyAsString().contains(EN_PROCESO);
    }

    /**
     * Le pregunta a {@code tarifas}. Vacio significa que el tarifario dice que es gratuita (cotiza cero). Cualquier respuesta
     * de error, un cuerpo ausente o una falla de transporte se deja propagar.
     */
    private Optional<Respuesta> pedir(
            String hechoGenerador, UUID referenciaId, Dinero montoBase, String claveIdempotencia) {
        var cuerpo = new Pedido(
                codigoTarifario,
                hechoGenerador,
                referenciaTipoDe(hechoGenerador),
                referenciaId,
                new Importe(
                        montoBase.monto().toPlainString(), montoBase.moneda().name()));
        try {
            var salida = rest.post()
                    .uri("/comisiones/cotizaciones")
                    .header("Idempotency-Key", claveIdempotencia)
                    .headers(ClienteDeServicio::propagarElToken)
                    .body(cuerpo)
                    .retrieve()
                    .body(Respuesta.class);
            if (salida == null) {
                throw new IllegalStateException("tarifas respondio sin cuerpo");
            }
            exigirQueSeaDeEsteImporte(salida, montoBase);
            // Un concepto GRATUITO contesta 0: no hay precio que aceptar.
            return new BigDecimal(salida.montoTotal().monto()).signum() == 0 ? Optional.empty() : Optional.of(salida);
        } catch (RestClientResponseException respondio) {
            if (respondio.getResponseBodyAsString().contains(SIN_CONCEPTO)) {
                BITACORA.error(
                        "SIN TARIFA para {}: se rechaza la operacion. Falta su concepto en el tarifario {}.",
                        hechoGenerador,
                        codigoTarifario);
                throw new SinTarifa();
            }
            throw respondio;
        }
    }

    /** El precio de otro importe no es el precio de esta operacion. Un tarifas anterior a 5.3.0 no lo informa. */
    private static void exigirQueSeaDeEsteImporte(Respuesta salida, Dinero montoBase) {
        var cotizado = salida.montoBase();
        if (cotizado != null
                && (!montoBase.moneda().name().equals(cotizado.moneda())
                        || montoBase.monto().compareTo(new BigDecimal(cotizado.monto())) != 0)) {
            throw new IllegalStateException("tarifas cotizo otro importe que el pedido");
        }
    }

    private static Cotizacion gratuita(Dinero montoBase) {
        var cero = Dinero.cero(montoBase.moneda());
        return new Cotizacion(Optional.empty(), montoBase, cero, cero, cero, Optional.empty(), true);
    }

    /**
     * Lo que {@code costoDe} devuelve cuando {@code tarifas} no contesta ni despues de
     * reintentar, o cuando el circuito esta abierto (H4.S2.M4). Mismo resultado externo
     * que el catch original: quien pregunta ve "no se pudo cotizar" y rechaza — nunca
     * un retiro sale sin costo conocido.
     */
    @SuppressWarnings("unused")
    private Optional<Dinero> costoDeFallback(
            String hechoGenerador, UUID referenciaId, Dinero montoBase, String claveIdempotencia, Throwable falla) {
        return Optional.empty();
    }

    @Override
    public boolean aceptar(UUID cotizacionId) {
        try {
            var salida = rest.post()
                    .uri("/comisiones/cotizaciones/{id}/aceptacion", cotizacionId)
                    .headers(ClienteDeServicio::propagarElToken)
                    .retrieve()
                    .body(Aceptacion.class);
            // El contrato: 200 es «aceptada, o ya estaba aceptada», y `aceptada=false` es lo segundo. Dos envios
            // simultaneos
            // del mismo retiro aceptan el mismo precio: el que llega despues no es un rechazo.
            return salida != null;
        } catch (RuntimeException sinAceptar) {
            // Vencida, inexistente o sin respuesta: la persona no acepto un precio vigente.
            return false;
        }
    }

    /** Cada hecho generador se cotiza contra el tipo de referencia del contrato que le corresponde. */
    static String referenciaTipoDe(String hechoGenerador) {
        return switch (hechoGenerador) {
            case "RECARGA_ACREDITADA" -> "ORDEN_RECARGA";
            case "RETIRO_EJECUTADO" -> "ORDEN_RETIRO";
            default -> "TRANSACCION_BILLETERA";
        };
    }

    private static Cotizacion aCotizacion(Respuesta r, Dinero base) {
        var moneda = base.moneda();
        return new Cotizacion(
                Optional.of(r.cotizacionId()),
                base,
                Dinero.de(new BigDecimal(r.montoComision().monto()), moneda),
                Dinero.de(new BigDecimal(r.montoImpuesto().monto()), moneda),
                Dinero.de(new BigDecimal(r.montoTotal().monto()), moneda),
                Optional.ofNullable(r.validaHasta()),
                false);
    }

    /** {@code tarifas} contesto que a esa operacion le falta su tarifa. */
    private static final class SinTarifa extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /**
     * Lo que este servicio usa de la respuesta. Ignora el resto A PROPOSITO: el JSON del servicio es estricto ({@code
     * fail-on-unknown-properties}) y {@code tarifas} manda ademas {@code desglose} y {@code esNueva}. Sin esto, con
     * cualquier tarifa cargada no habia precio: ni retiro, ni pago a un negocio; solo andaba lo gratuito.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Respuesta(
            UUID cotizacionId,
            Importe montoBase,
            Importe montoComision,
            Importe montoImpuesto,
            Importe montoTotal,
            OffsetDateTime validaHasta) {}

    /**
     * Lo que se pide, en orden FIJO: {@code tarifas} resume los bytes del cuerpo para reconocer un reintento. Con un {@code
     * Map.of}, cuyo orden cambia en cada arranque, reintentar un cobro despues de un reinicio daba 409 «con otro cuerpo» y el
     * negocio quedaba sin cobrar hasta que la clave vencia (24 horas).
     *
     * @param referenciaTipo tarifas solo admite ENTREGA_FONDO, ORDEN_RECARGA, ORDEN_RETIRO, PAGO, PERIODO y
     *     TRANSACCION_BILLETERA
     */
    @JsonPropertyOrder({"codigoTarifario", "hechoGenerador", "referenciaTipo", "referenciaId", "montoBase"})
    private record Pedido(
            String codigoTarifario,
            String hechoGenerador,
            String referenciaTipo,
            UUID referenciaId,
            Importe montoBase) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonPropertyOrder({"monto", "moneda"})
    private record Importe(String monto, String moneda) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Aceptacion(boolean aceptada) {}
}
