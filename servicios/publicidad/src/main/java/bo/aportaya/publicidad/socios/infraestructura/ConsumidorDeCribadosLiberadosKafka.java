package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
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
 * CU-143 paso 6a (E7) · consume {@code cumplimiento.cribado_liberado} ({cribadoId, referenciaId, liberadoPor}): el oficial levanto
 * el freno de una coincidencia confirmada (R-PUB-35). Idempotente por evento y por estado. Si llega antes que el
 * {@code cribado_resuelto} que la confirmo (son dos temas), falla y se reintenta: no se pierde ni se adelanta. El motivo no
 * viaja: queda en cumplimiento.
 */
@Component
public class ConsumidorDeCribadosLiberadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCribadosLiberadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.socios.cribado_liberado";

    private final Datos datos;
    private final ControlesEnListasRepositorio controles;
    private final FrenoDelNegocio freno;
    private final TransactionTemplate transaccion;
    private final Reloj reloj;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeCribadosLiberadosKafka(
            Datos datos,
            ControlesEnListasRepositorio controles,
            FrenoDelNegocio freno,
            PlatformTransactionManager tx,
            Reloj reloj) {
        this.datos = datos;
        this.controles = controles;
        this.freno = freno;
        this.transaccion = new TransactionTemplate(tx);
        this.reloj = reloj;
    }

    @KafkaListener(topics = "aportaya.cumplimiento.cribado_liberado", groupId = "${spring.application.name}-socios")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si movio un expediente. */
    public boolean procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("cribado_liberado ilegible", ilegible);
        }
        UUID cribadoId = UUID.fromString(e.path("cribadoId").asText());
        UUID socioId = UUID.fromString(e.path("referenciaId").asText());
        UUID quien = UUID.fromString(e.path("liberadoPor").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Boolean movio = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false; // ya procesado
            }
            int liberadas = freno.avisando(
                    dsl,
                    socioId,
                    correlationId,
                    () -> controles.liberar(
                            dsl, socioId, cribadoId, quien, reloj.ahora().atOffset(ZoneOffset.UTC)));
            if (liberadas == 0) {
                throw new IllegalStateException(
                        "cribado_liberado de una coincidencia que todavia no figura confirmada");
            }
            return true;
        }));
        BITACORA.info("cribado_liberado {} cribado {} -> {}", eventoId, cribadoId, movio);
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
