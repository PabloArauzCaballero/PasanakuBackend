package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteAplicado;
import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo.AporteCobrado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * B-42 · el borde con Kafka de {@link AvisosDelCiclo}: escucha {@code aportes.aporte_cobrado},
 * {@code nucleo_financiero.aporte_aplicado} y {@code nucleo_financiero.aporte_no_aplicado}.
 *
 * <p>No decide nada: lee el sobre (cabeceras {@code event_id} y {@code correlation_id}; cuerpo JSON) y se lo entrega.
 * Contratos: {@code contratos/pactos/aportes-notificaciones-aporte-cobrado.json} y
 * {@code nucleo-financiero-notificaciones-aporte-aplicado.json}. Un mensaje mal formado se RECHAZA con
 * {@link IllegalArgumentException} — la plataforma lo manda a la cola muerta sin reintentar (B-13) — y no se marca
 * consumido.
 *
 * <p>La traza la pone en el MDC el interceptor de la plataforma ({@code trace_id} del evento, B-28); el contexto del
 * caso de uso lleva el {@code correlation_id} del evento, que es el que se propaga a la notificacion y a lo que emita.
 *
 * <p>APAGADO por omision ({@code aportaya.notificaciones.avisos-del-ciclo.habilitado}, R12-09): ver la anotacion.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.notificaciones.avisos-del-ciclo.habilitado",
        havingValue = "true",
        // R12-09 (REV-12): APAGADO por omision mientras D-1 siga abierta. Las plantillas aprobadas piden el nombre del
        // grupo y el periodo, que aportes no publica: encendido, el cliente leeria «al grupo (sin dato)». Se enciende
        // cuando el productor publique esos datos (o se apruebe una plantilla sin ellos).
        matchIfMissing = false)
public class ConsumidorDeAvisosDelCicloKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAvisosDelCicloKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisosDelCiclo avisos;

    public ConsumidorDeAvisosDelCicloKafka(AvisosDelCiclo avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(topics = "aportaya.aportes.aporte_cobrado", groupId = "${spring.application.name}-avisos-cobrado")
    public void alCobrarAporte(ConsumerRecord<String, String> registro) {
        AporteCobrado cobro = leerCobro(registro);
        var resultado = avisos.alCobrarAporte(cobro, contexto(registro));
        // Identificadores y resultado; nunca importes ni datos de personas (regla 90.2.1).
        BITACORA.info("aporte cobrado {} (pago {}) -> {}", cobro.eventoId(), cobro.pagoId(), resultado);
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.aporte_aplicado",
            groupId = "${spring.application.name}-avisos-aplicado")
    public void alAplicarAporte(ConsumerRecord<String, String> registro) {
        AporteAplicado aplicado = leerAplicado(registro);
        var resultado = avisos.alAplicarAporte(aplicado, contexto(registro));
        BITACORA.info("aporte aplicado {} (pago {}) -> {}", aplicado.eventoId(), aplicado.pagoId(), resultado);
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.aporte_no_aplicado",
            groupId = "${spring.application.name}-avisos-no-aplicado")
    public void alNoAplicarAporte(ConsumerRecord<String, String> registro) {
        AporteAplicado noAplicado = leerAplicado(registro);
        var resultado = avisos.alNoAplicarAporte(noAplicado, contexto(registro));
        BITACORA.info("aporte no aplicado {} (pago {}) -> {}", noAplicado.eventoId(), noAplicado.pagoId(), resultado);
    }

    static AporteCobrado leerCobro(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = cuerpo(registro);
            // Moneda.valueOf rechaza (IllegalArgumentException) una moneda que el sistema no opera.
            String moneda = Moneda.valueOf(texto(cuerpo, "moneda")).name();
            BigDecimal monto = new BigDecimal(texto(cuerpo, "monto"));
            if (monto.signum() <= 0 || monto.scale() > 2) {
                throw new IllegalArgumentException("El importe del evento no es un monto valido");
            }
            return new AporteCobrado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    uuid(cuerpo, "pagoId"),
                    uuid(cuerpo, "usuarioId"),
                    monto,
                    moneda,
                    // R12-04: opcional en el pacto (eventos viejos no lo traen: entonces es el aporte al grupo).
                    cuerpo.hasNonNull("tipo") && !cuerpo.get("tipo").asText().isBlank()
                            ? cuerpo.get("tipo").asText()
                            : null,
                    rotulo(cuerpo));
        } catch (JsonProcessingException | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    /**
     * B-58 (pacto v2): {@code grupoNombre} y {@code periodoNumero} vienen los dos o ninguno. Ninguno: {@code null}
     * (aportes v1, no se avisa). Uno sin el otro, un nombre que no es texto o en blanco, o un periodo que no es un
     * entero JSON {@code >= 1}: el evento no cumple el pacto y se rechaza (cola muerta), no se adivina.
     */
    private static AvisosDelCiclo.Rotulo rotulo(JsonNode cuerpo) {
        boolean hayNombre = cuerpo.hasNonNull("grupoNombre");
        boolean hayPeriodo = cuerpo.hasNonNull("periodoNumero");
        if (!hayNombre && !hayPeriodo) {
            return null;
        }
        JsonNode nombre = cuerpo.get("grupoNombre");
        JsonNode periodo = cuerpo.get("periodoNumero");
        if (!hayNombre
                || !hayPeriodo
                || !nombre.isTextual()
                || !periodo.isIntegralNumber()
                || !periodo.canConvertToInt()) {
            throw new IllegalArgumentException("El rotulo del cobro (grupoNombre/periodoNumero) no cumple el pacto v2");
        }
        return new AvisosDelCiclo.Rotulo(nombre.asText().strip(), periodo.intValue());
    }

    static AporteAplicado leerAplicado(ConsumerRecord<String, String> registro) {
        try {
            return new AporteAplicado(
                    UUID.fromString(cabecera(registro, "event_id")), uuid(cuerpo(registro), "pagoId"));
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    /** El sistema actua, con el {@code correlation_id} del evento como su traza de negocio. */
    static ContextoSesion contexto(ConsumerRecord<String, String> registro) {
        UUID correlacion = UUID.fromString(cabecera(registro, "correlation_id"));
        return ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlacion.toString()));
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) throws JsonProcessingException {
        JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
        if (cuerpo == null || !cuerpo.isObject()) {
            throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
        }
        return cuerpo;
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (!cuerpo.hasNonNull(campo) || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
