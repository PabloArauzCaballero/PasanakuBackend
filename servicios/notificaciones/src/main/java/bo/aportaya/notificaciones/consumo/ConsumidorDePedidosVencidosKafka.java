package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDePedidoVencido;
import bo.aportaya.notificaciones.aplicacion.AvisoDePedidoVencido.PedidoVencido;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link AvisoDePedidoVencido}. Un mensaje sin sobre completo o con otra forma se rechaza sin consumir. */
@Component
@ConditionalOnProperty(
        name = "aportaya.notificaciones.pedidos-vencidos.habilitado",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDePedidosVencidosKafka {

    static final String TEMA = "aportaya." + AvisoDePedidoVencido.TIPO_DEL_EVENTO;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisoDePedidoVencido avisos;

    public ConsumidorDePedidosVencidosKafka(AvisoDePedidoVencido avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(topics = TEMA, groupId = "${spring.application.name}-pedidos-vencidos")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        avisos.registrar(leer(mensaje));
    }

    static PedidoVencido leer(ConsumerRecord<String, String> mensaje) {
        try {
            JsonNode carga = JSON.readTree(mensaje.value() == null ? "" : mensaje.value());
            return new PedidoVencido(
                    cabecera(mensaje, "event_id"),
                    UUID.fromString(carga.path("pedidoId").asText()),
                    UUID.fromString(carga.path("grupoId").asText()),
                    UUID.fromString(carga.path("solicitadaPor").asText()),
                    cabecera(mensaje, "correlation_id"));
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El aviso de pedido vencido no es JSON", ilegible);
        }
    }

    private static UUID cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
