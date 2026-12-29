package bo.aportaya.publicidad.consumo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import com.fasterxml.jackson.core.JsonProcessingException;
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
 * CU-162 · la decision que dos personas confirmaron en {@code conversaciones}. Se anota una vez por evento, en la misma
 * transaccion que la marca de consumido; la ejecucion va despues y, si el nucleo no contesta, la retoma el trabajo.
 */
@Component
public class ConsumidorDeResolucionesKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeResolucionesKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.compras.reclamo_resuelto";

    private final Datos datos;
    private final CU162ReclamoDeEntrega reclamos;
    private final TransactionTemplate transaccion;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeResolucionesKafka(Datos datos, CU162ReclamoDeEntrega reclamos, PlatformTransactionManager tx) {
        this.datos = datos;
        this.reclamos = reclamos;
        this.transaccion = new TransactionTemplate(tx);
    }

    @KafkaListener(
            topics = "aportaya.conversaciones.reclamo_de_entrega_resuelto",
            groupId = "${spring.application.name}-reclamos",
            properties = {"auto.offset.reset=earliest"})
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si el evento era nuevo. */
    public boolean procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        UUID compraId;
        UUID reclamoId;
        String decision;
        try {
            JsonNode e = JSON.readTree(cuerpo);
            compraId = UUID.fromString(e.path("compraId").asText());
            reclamoId = UUID.fromString(e.path("reclamoId").asText());
            decision = e.path("resolucion").asText();
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("reclamo_de_entrega_resuelto ilegible");
        }
        if (!"NEGOCIO".equals(decision) && !"CLIENTE".equals(decision)) {
            throw new IllegalArgumentException("reclamo_de_entrega_resuelto: resolucion fuera del contrato");
        }
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        boolean nuevo = Boolean.TRUE.equals(transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false;
            }
            Datos.comoSistema(dsl, () -> {
                reclamos.anotarDecision(dsl, compraId, reclamoId, decision);
                return null;
            });
            return true;
        })));
        try {
            reclamos.ejecutar(compraId, sistema);
        } catch (RuntimeException sinEjecutar) {
            BITACORA.warn(
                    "compra {}: decision anotada y sin ejecutar ({}); la retoma el trabajo",
                    compraId,
                    sinEjecutar.getClass().getSimpleName());
        }
        return nuevo;
    }

    private static UUID cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
