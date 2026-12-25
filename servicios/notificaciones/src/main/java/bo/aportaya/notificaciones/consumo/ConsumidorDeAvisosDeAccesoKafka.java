package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador;
import bo.aportaya.notificaciones.aplicacion.AvisoDeAccesoDeOperador.Aviso;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisoDeAccesoDeOperador} (B-06): escucha {@code aportaya.identidad.aviso_de_acceso_solicitado}
 * (el tema es {@code "aportaya." + tipo}, como lo publica el relevo del outbox).
 *
 * <p>Lee del sobre {@code event_id}, {@code type} y {@code correlation_id}; de la carga v1 solo lo que el contrato
 * declara (CU-08 «Contrato de eventos»). Un mensaje sin sobre completo, de otro tipo o con una carga que no es la v1 se
 * RECHAZA: sin {@code event_id} no hay idempotencia posible, y adivinar una carga distinta es avisar mal.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.notificaciones.aviso-de-acceso.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeAvisosDeAccesoKafka {

    static final String TEMA = "aportaya." + AvisoDeAccesoDeOperador.TIPO_DEL_EVENTO;
    static final String TEMA_EN_ESPERA = "aportaya." + AvisoDeAccesoDeOperador.TIPO_EN_ESPERA;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDeAccesoDeOperador avisos;

    public ConsumidorDeAvisosDeAccesoKafka(AvisoDeAccesoDeOperador avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(
            topics = {TEMA, TEMA_EN_ESPERA},
            groupId = "${spring.application.name}-avisos-de-acceso")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        avisos.registrar(eventoId(mensaje), leer(mensaje));
    }

    static UUID eventoId(ConsumerRecord<String, String> mensaje) {
        try {
            return UUID.fromString(cabecera(mensaje, "event_id"));
        } catch (IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El aviso de acceso no trae un event_id valido", ilegible);
        }
    }

    static Aviso leer(ConsumerRecord<String, String> mensaje) {
        try {
            String tipo = cabecera(mensaje, "type");
            if (!AvisoDeAccesoDeOperador.TIPO_DEL_EVENTO.equals(tipo)
                    && !AvisoDeAccesoDeOperador.TIPO_EN_ESPERA.equals(tipo)) {
                throw new IllegalArgumentException("tipo inesperado: " + tipo);
            }
            UUID correlacion = UUID.fromString(cabecera(mensaje, "correlation_id"));
            if (mensaje.value() == null) {
                throw new IllegalArgumentException("el evento no trae carga");
            }
            JsonNode carga = JSON.readTree(mensaje.value());
            if (carga == null || !carga.isObject()) {
                throw new IllegalArgumentException("la carga no es un objeto");
            }
            JsonNode lista = carga.get("destinatarios");
            if (lista == null || !lista.isArray()) {
                throw new IllegalArgumentException("la carga no trae la lista de destinatarios");
            }
            List<UUID> destinatarios = new ArrayList<>();
            lista.forEach(d -> destinatarios.add(UUID.fromString(d.asText())));
            return Aviso.deV1(
                    texto(carga, "version"),
                    texto(carga, "eventoNotificable"),
                    texto(carga, "canal"),
                    texto(carga, "accion"),
                    UUID.fromString(texto(carga, "afectadoId")),
                    destinatarios,
                    correlacion,
                    carga.hasNonNull("habilitadaDesde")
                            ? java.time.OffsetDateTime.parse(
                                    carga.get("habilitadaDesde").asText())
                            : null);
        } catch (JsonProcessingException | IllegalArgumentException | java.time.DateTimeException ilegible) {
            throw new IllegalArgumentException(
                    "El aviso de acceso no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(JsonNode carga, String campo) {
        JsonNode valor = carga.get(campo);
        if (valor == null || !valor.isTextual()) {
            throw new IllegalArgumentException("falta el campo " + campo);
        }
        return valor.asText();
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
