package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.publicidad.socios.dominio.DatoPedido;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Set;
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
 * CU-143 paso 6a (E7) · consume {@code cumplimiento.cribado_datos_pedidos} ({cribadoId, referenciaId, datos}): el oficial
 * necesita algo mas antes de decidir y el expediente queda OBSERVADO con esa lista. Idempotente por evento, en la MISMA
 * transaccion que el cambio; si la coincidencia ya se resolvio, no cambia nada, y si todavia no esta anotada se reintenta. Un dato fuera de la lista se rechaza (cola
 * muerta): nunca se muestra un texto libre de cumplimiento.
 */
@Component
public class ConsumidorDeDatosPedidosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeDatosPedidosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.socios.cribado_datos_pedidos";

    private final Datos datos;
    private final CoincidenciasRepositorio coincidencias;
    private final ControlesEnListasRepositorio controles;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeDatosPedidosKafka(
            Datos datos,
            CoincidenciasRepositorio coincidencias,
            ControlesEnListasRepositorio controles,
            PlatformTransactionManager tx,
            Reloj reloj) {
        this.datos = datos;
        this.coincidencias = coincidencias;
        this.controles = controles;
        this.transaccion = new TransactionTemplate(tx);
        this.reloj = reloj;
    }

    @KafkaListener(
            topics = "aportaya.cumplimiento.cribado_datos_pedidos",
            groupId = "${spring.application.name}-socios")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si movio un expediente. */
    public boolean procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("cribado_datos_pedidos ilegible", ilegible);
        }
        Set<DatoPedido> datosPedidos = EnumSet.noneOf(DatoPedido.class);
        e.path("datos").forEach(d -> datosPedidos.add(DatoPedido.valueOf(d.asText())));
        if (datosPedidos.isEmpty()) {
            throw new IllegalArgumentException("cribado_datos_pedidos sin datos");
        }
        UUID cribadoId = UUID.fromString(e.path("cribadoId").asText());
        UUID socioId = UUID.fromString(e.path("referenciaId").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Boolean movio = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false; // ya procesado
            }
            if (!controles.exigirAnotado(dsl, socioId, cribadoId)) {
                return false; // de un negocio que no es de esta base
            }
            return coincidencias.observar(
                            dsl,
                            cribadoId,
                            DatoPedido.motivo(datosPedidos),
                            reloj.ahora().atOffset(ZoneOffset.UTC))
                    > 0;
        }));
        BITACORA.info("cribado_datos_pedidos {} cribado {} -> {}", eventoId, cribadoId, movio);
        return Boolean.TRUE.equals(movio);
    }

    private static UUID cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
