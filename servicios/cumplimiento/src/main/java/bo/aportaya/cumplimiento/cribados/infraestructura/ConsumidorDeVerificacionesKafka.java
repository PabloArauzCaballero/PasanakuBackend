package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.aplicacion.FrenoDeSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Condicion 125 · una identidad aprobada en {@code kyc} deja a la persona en espera de su cribado. Solo anota y la frena
 * hasta que se la criba: no llama a nadie, asi una dependencia caida no traba el topico. Idempotente por {@code verificacion_id}: repetir no agrega nada.
 */
/* Apagado por omision: sin identidad ni kyc nadie se cribaria y toda alta quedaria frenada. */
@Component
@ConditionalOnProperty(name = "cumplimiento.cribado.personas.habilitado", havingValue = "true")
public class ConsumidorDeVerificacionesKafka {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-000000000125");

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final PersonasPorCribarRepositorio esperas;
    private final FrenoDeSalidas freno;
    private final ControlDePersonasRepositorio control;
    private final Reloj reloj;

    public ConsumidorDeVerificacionesKafka(
            Datos datos,
            TransactionTemplate transaccion,
            PersonasPorCribarRepositorio esperas,
            FrenoDeSalidas freno,
            ControlDePersonasRepositorio control,
            Reloj reloj) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.esperas = esperas;
        this.freno = freno;
        this.control = control;
        this.reloj = reloj;
    }

    @KafkaListener(topics = "aportaya.kyc.verificacion_resuelta", groupId = "${spring.application.name}-cribado")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        Header h = registro.headers().lastHeader("correlation_id");
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera correlation_id");
        }
        Header cuando = registro.headers().lastHeader("occurred_at");
        procesar(
                UUID.fromString(new String(h.value(), StandardCharsets.UTF_8)),
                cuando == null || cuando.value() == null
                        ? reloj.ahora()
                        : Instant.parse(new String(cuando.value(), StandardCharsets.UTF_8)),
                registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si dejo a alguien en espera. */
    public boolean procesar(UUID correlacion, Instant ocurrida, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("verificacion_resuelta ilegible", ilegible);
        }
        if (e == null || !e.path("decision").isTextual()) {
            throw new IllegalArgumentException("verificacion_resuelta sin decision");
        }
        if (!"APROBADA".equals(e.path("decision").asText())) {
            return false;
        }
        UUID usuarioId = UUID.fromString(e.path("usuarioId").asText());
        UUID verificacionId = UUID.fromString(e.path("verificacionId").asText());
        ContextoSesion ctx = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        return Boolean.TRUE.equals(transaccion.execute(t -> datos.conContexto(ctx, dsl -> {
            OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
            var desde = control.estado(dsl).flatMap(SituacionDelControl.Estado::desde);
            if (desde.isEmpty()) {
                return false;
            }
            // Una aprobacion de antes de encenderlo es de alguien que ya opera: la alcanza el recorrido.
            if (ocurrida.isBefore(desde.get().toInstant())) {
                esperas.yaOperaba(dsl, usuarioId, verificacionId, ahora);
                return false;
            }
            var espera = esperas.pedir(dsl, usuarioId, verificacionId, yaOperaba(e, desde.get()), ahora);
            espera.ifPresent(id -> freno.porAlta(dsl, usuarioId, id, correlacion));
            return espera.isPresent();
        })));
    }

    /**
     * Si la primera aprobacion de esa persona es anterior al control: esta es una renovacion. Lo dice kyc, su dueno, porque el
     * aviso viejo pudo llegar con el control apagado. Sin el dato se la toma por un alta: falla cerrado.
     */
    private static boolean yaOperaba(JsonNode e, OffsetDateTime desde) {
        String primera = e.path("primeraAprobacionEn").asText("");
        return !primera.isEmpty() && Instant.parse(primera).isBefore(desde.toInstant());
    }
}
