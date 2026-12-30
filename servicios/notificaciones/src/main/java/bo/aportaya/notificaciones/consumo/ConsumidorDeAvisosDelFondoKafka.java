package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDelFondoDelGrupo;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisoDelFondoDelGrupo}. */
@Component
public class ConsumidorDeAvisosDelFondoKafka {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDelFondoDelGrupo aviso;

    public ConsumidorDeAvisosDelFondoKafka(AvisoDelFondoDelGrupo aviso) {
        this.aviso = aviso;
    }

    @KafkaListener(
            topics = "aportaya.garantia.cobertura_sin_saldo",
            groupId = "${spring.application.name}-fondo-sin-saldo")
    public void sinSaldo(ConsumerRecord<String, String> registro) {
        avisar(registro);
    }

    @KafkaListener(topics = "aportaya.garantia.fondo_en_alerta", groupId = "${spring.application.name}-fondo-en-alerta")
    public void enAlerta(ConsumerRecord<String, String> registro) {
        avisar(registro);
    }

    @KafkaListener(
            topics = "aportaya.garantia.cierre_frenado",
            groupId = "${spring.application.name}-fondo-cierre-frenado")
    public void cierreFrenado(ConsumerRecord<String, String> registro) {
        avisar(registro);
    }

    private void avisar(ConsumerRecord<String, String> registro) {
        try {
            var cuerpo = JSON.readTree(registro.value());
            aviso.avisar(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(cuerpo.path("grupoId").asText()),
                    UUID.fromString(cabecera(registro, "correlation_id")));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
