package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ClienteDeServicio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Consulta.Hallazgo;
import bo.aportaya.publicidad.socios.dominio.SocioDeLaCompra;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * {@link BilleteraDeCompras} por el contrato de {@code nucleo-financiero} 1.9.0 (CORR-C H5), con tiempo maximo y
 * circuit breaker ({@link ClienteConCircuito}, regla 98.2.1 y 98.2.3). Sin reintento automatico: el reintento es del
 * caso de uso, con la MISMA clave de idempotencia (regla 98.2.2).
 *
 * <p>Identidad: retener va con el token de la PERSONA (nucleo verifica que la billetera sea suya, BOLA en el dueno del
 * dato); marcar, pagar y liberar van con la identidad de SERVICIO de publicidad ({@code SERVICIO_PUBLICIDAD}, regla
 * 98.6), nunca con el token del aliado que confirma ni con el de la persona (revision F1-bis: el titular no cierra
 * una retencion de compra).
 *
 * <p>FALLBACK declarado (falla cerrado): red caida, timeout, circuito abierto, 5xx, sin credencial o cuerpo ilegible →
 * {@code NO_DISPONIBLE}. Que 4xx es un rechazo lo dice {@link RechazoDeNucleo}. Solo identificadores en la bitacora
 * (regla 90.2.1).
 */
@Component
public class BilleteraPorHttp implements BilleteraDeCompras {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Logger BITACORA = LoggerFactory.getLogger(BilleteraPorHttp.class);

    private final ClienteConCircuito cliente;
    private final CredencialDeServicio servicio;
    private final SocioDeLaCompra socioDeLaCompra;
    private final Counter credencialRechazada;

    /** Sin atribucion al socio (pruebas previas a la Ola 2). */
    public BilleteraPorHttp(
            RestClient.Builder constructor,
            String urlDeNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio) {
        this(constructor, urlDeNucleo, circuito, servicio, SocioDeLaCompra.ninguno(), new SimpleMeterRegistry());
    }

    /**
     * MKT Ola 2 (H2.S5.M5, CU-148): la retencion de una compra nueva lleva {@code socioComercialId} (opcional en
     * {@code EntradaRetencion} de nucleo 1.10.0) para que nucleo la atribuya a la cuenta del socio. El socio se lee de
     * la compra, dato propio de publicidad; si no se puede leer, la retencion sale igual sin el campo (como antes).
     */
    @Autowired
    public BilleteraPorHttp(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.nucleo-financiero}") String urlDeNucleo,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio servicio,
            SocioDeLaCompra socioDeLaCompra,
            MeterRegistry metricas) {
        this.cliente = new ClienteConCircuito(constructor, urlDeNucleo, "nucleo-financiero", circuito);
        this.servicio = servicio;
        this.socioDeLaCompra = socioDeLaCompra;
        this.credencialRechazada = Counter.builder("aportaya.publicidad.billetera.credencial_rechazada")
                .description("Nucleo no acepta la identidad de servicio de publicidad: nadie cobra hasta arreglarla")
                .register(metricas);
    }

    @Override
    public Respuesta retener(Apartado a, String clave) {
        Optional<UUID> socio;
        try {
            socio = socioDeLaCompra.de(a.compraId());
        } catch (RuntimeException noSePudoLeer) {
            // Falla cerrado (R0-641 #9, regla 91): sin saber si la compra es de un socio, nucleo atribuiria el dinero a
            // OBLIGACION_ALIADOS y no a la cuenta del socio. No se retiene; CU-139 compensa como ante nucleo caido.
            BITACORA.warn("retencion no pedida: no se pudo leer el socio de la compra {}", a.compraId());
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        Map<String, Object> cuerpo = cuerpoDeRetencion(a, socio);
        return llamar(
                rest -> rest.post()
                        .uri("/billetera/retenciones")
                        .headers(ClienteDeServicio::propagarElToken)
                        .header("Idempotency-Key", clave)
                        .body(cuerpo)
                        .retrieve()
                        .body(JsonNode.class),
                r -> Respuesta.hecho(
                        UUID.fromString(r.path("retencionId").asText()),
                        OffsetDateTime.parse(r.path("expiraEn").asText())));
    }

    /**
     * Siempre los mismos bytes para la misma compra: nucleo guarda la huella del cuerpo, y un reintento distinto es un
     * conflicto aunque diga lo mismo. Por eso el orden es fijo ({@code Map.of} cambia el suyo en cada arranque) y la
     * fecha va en UTC.
     */
    private static Map<String, Object> cuerpoDeRetencion(Apartado a, Optional<UUID> socio) {
        var cuerpo = new LinkedHashMap<String, Object>();
        cuerpo.put("cuentaBilleteraId", a.cuentaBilleteraId().toString());
        var monto = new LinkedHashMap<String, Object>();
        monto.put("monto", a.monto().toPlainString());
        monto.put("moneda", a.moneda());
        cuerpo.put("monto", monto);
        cuerpo.put("motivo", "COMPRA_A_ALIADO");
        cuerpo.put("referenciaTipo", "COMPRA_A_ALIADO");
        cuerpo.put("referenciaId", a.compraId().toString());
        cuerpo.put("expiraEn", a.expiraEn().toInstant().toString());
        socio.ifPresent(s -> cuerpo.put("socioComercialId", s.toString()));
        // Sin evidencia no va el campo: vacio es un 400 de esquema.
        // Si la compra se admite igual o falta confirmarla (AP-CU13-12) lo decide nucleo, que tiene la exigencia.
        a.evidenciaMfa().filter(e -> !e.isBlank()).ifPresent(e -> {
            var confirmacion = new LinkedHashMap<String, Object>();
            confirmacion.put("publicacionId", a.publicacionId().toString());
            confirmacion.put("claveDeCompra", a.claveDeCompra());
            confirmacion.put("evidenciaMfa", e);
            cuerpo.put("confirmacionDeCompra", confirmacion);
        });
        return cuerpo;
    }

    @Override
    public Respuesta marcarEjecucionPendiente(UUID retencionId, String clave) {
        Optional<String> token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        return comoServicio(
                rest -> {
                    rest.post()
                            .uri("/billetera/retenciones/{id}/ejecucion-pendiente", retencionId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                            .header("Idempotency-Key", clave)
                            .retrieve()
                            .toBodilessEntity();
                    return JSON.createObjectNode();
                },
                r -> Respuesta.hecho(retencionId, null));
    }

    @Override
    public Respuesta pagar(UUID retencionId, String clave) {
        Optional<String> token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        return comoServicio(
                rest -> rest.post()
                        .uri("/billetera/retenciones/{id}/pago-a-aliado", retencionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                        .header("Idempotency-Key", clave)
                        .retrieve()
                        .body(JsonNode.class),
                r -> Respuesta.hecho(UUID.fromString(r.path("transaccionId").asText()), null));
    }

    /**
     * La cancelacion de la compra: {@code liberarRetencionDeCompra} con la identidad de SERVICIO (revision F1-bis). El
     * titular ya no puede cerrar una retencion {@code COMPRA_A_ALIADO} por {@code /cierre}: quien sea dueno de la compra
     * lo verifico este servicio antes de llamar.
     */
    @Override
    public Respuesta liberar(UUID retencionId, String clave) {
        Optional<String> token = servicio.vigente();
        if (token.isEmpty()) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        return comoServicio(
                rest -> rest.post()
                        .uri("/billetera/retenciones/{id}/liberacion-de-compra", retencionId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                        .header("Idempotency-Key", clave)
                        .retrieve()
                        .body(JsonNode.class),
                r -> Respuesta.hecho(retencionId, null));
    }

    @Override
    public Consulta consultar(UUID compraId) {
        Optional<String> token = servicio.vigente();
        if (token.isEmpty()) {
            return Consulta.de(Hallazgo.NO_DISPONIBLE, "SIN_CREDENCIAL");
        }
        var leida = new AtomicReference<Consulta>();
        Respuesta r = comoServicio(
                rest -> rest.get()
                        .uri("/billetera/retenciones-de-compra/{id}", compraId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token.get())
                        .retrieve()
                        .body(JsonNode.class),
                cuerpo -> {
                    leida.set(hallazgo(compraId, cuerpo));
                    return Respuesta.hecho(null, null);
                });
        // Un 404 no es «no se aparto nada»: puede ser del gateway, o de un nucleo que todavia no tiene esta consulta.
        return r.resultado() == Resultado.HECHO ? leida.get() : Consulta.de(Hallazgo.NO_DISPONIBLE, r.codigo());
    }

    private static Consulta hallazgo(UUID compraId, JsonNode cuerpo) {
        if (!compraId.toString().equals(cuerpo.path("compraId").asText()) || !cuerpo.has("retencion")) {
            return Consulta.de(Hallazgo.NO_DISPONIBLE, "ILEGIBLE");
        }
        JsonNode retencion = cuerpo.get("retencion");
        if (retencion.isNull()) {
            return Consulta.de(Hallazgo.NINGUNA, "");
        }
        String estado = retencion.path("estado").asText();
        var id = Optional.of(UUID.fromString(retencion.path("retencionId").asText()));
        return switch (estado) {
            case "VIGENTE" ->
                new Consulta(
                        Hallazgo.APARTADA,
                        id,
                        Optional.of(
                                OffsetDateTime.parse(retencion.path("expiraEn").asText())),
                        "");
            case "LIBERADA", "VENCIDA" -> new Consulta(Hallazgo.DEVUELTA, id, Optional.empty(), "");
            default -> Consulta.de(Hallazgo.NO_DISPONIBLE, "EJECUTADA".equals(estado) ? estado : "ILEGIBLE");
        };
    }

    /** Un 401 o un 403 aca no es de la persona: es la credencial o el permiso de publicidad, y tiene su alarma. */
    private Respuesta comoServicio(Function<RestClient, JsonNode> llamada, Function<JsonNode, Respuesta> leer) {
        return llamar(
                rest -> {
                    try {
                        return llamada.apply(rest);
                    } catch (RestClientResponseException respondio) {
                        int estado = respondio.getStatusCode().value();
                        if (estado == 401 || estado == 403) {
                            credencialRechazada.increment();
                            BITACORA.error("nucleo no acepta la credencial de servicio de publicidad: HTTP {}", estado);
                        }
                        throw respondio;
                    }
                },
                leer);
    }

    private Respuesta llamar(Function<RestClient, JsonNode> llamada, Function<JsonNode, Respuesta> leer) {
        JsonNode cuerpo;
        try {
            cuerpo = cliente.ejecutar(llamada);
        } catch (RestClientResponseException respondio) {
            if (respondio.getStatusCode().is4xxClientError()) {
                return Respuesta.de(RechazoDeNucleo.clasificar(respondio), RechazoDeNucleo.codigoDe(respondio));
            }
            return Respuesta.de(Resultado.NO_DISPONIBLE, RechazoDeNucleo.codigoDe(respondio));
        } catch (RuntimeException noSePudo) {
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
        try {
            return leer.apply(cuerpo == null ? JSON.createObjectNode() : cuerpo);
        } catch (RuntimeException ilegible) {
            // Una respuesta 2xx que no se entiende no es un exito: no se sabe que paso.
            return Respuesta.de(Resultado.NO_DISPONIBLE);
        }
    }
}
