package bo.aportaya.publicidad.consumo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.publicidad.aplicacion.CU139ComprarAAliado;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El borde con Kafka de {@link CU139ComprarAAliado#alLiberarseLaRetencion} (REV-C R-C-04b): escucha
 * {@code nucleo_financiero.retencion_liberada} y, si la retencion es de una compra a un aliado, la cierra LIBERADA y
 * devuelve el stock. Idempotente por evento ({@code evento_consumido}, en la MISMA transaccion que el cierre) y por
 * estado (el UPDATE solo toca una compra RETENIDA o ENTREGA_CONFIRMADA): la entrega es at-least-once (regla 98.3.4).
 * Un sobre ilegible se rechaza (excepcion) y el contenedor lo reintenta / lo manda a la cola muerta.
 */
@Component
public class ConsumidorDeLiberacionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeLiberacionesKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.compras.retencion_liberada";

    private final Datos datos;
    private final CU139ComprarAAliado cu139;
    private final TransactionTemplate transaccion;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeLiberacionesKafka(Datos datos, CU139ComprarAAliado cu139, PlatformTransactionManager tx) {
        this.datos = datos;
        this.cu139 = cu139;
        this.transaccion = new TransactionTemplate(tx);
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.retencion_liberada",
            groupId = "${spring.application.name}-compras")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si cerro una compra. */
    public boolean procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("retencion_liberada ilegible", ilegible);
        }
        if (!"COMPRA_A_ALIADO".equals(e.path("referenciaTipo").asText())) {
            return false; // de otro motivo: no es de publicidad
        }
        UUID compraId = UUID.fromString(e.path("referenciaId").asText());
        UUID retencionId = UUID.fromString(e.path("retencionId").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Boolean cerro = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false; // ya procesado
            }
            return cu139.alLiberarseLaRetencion(dsl, compraId, retencionId, sistema);
        }));
        BITACORA.info("retencion_liberada {} compra {} -> {}", eventoId, compraId, cerro);
        return Boolean.TRUE.equals(cerro);
    }

    private static UUID cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
