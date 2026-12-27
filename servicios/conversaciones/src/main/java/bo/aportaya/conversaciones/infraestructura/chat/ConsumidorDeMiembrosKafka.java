package bo.aportaya.conversaciones.infraestructura.chat;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.SQLException;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Alimenta la replica {@code miembro_socio_chat} con {@code publicidad.miembro_de_socio_actualizado} (ADR-070 §2, CU-145):
 * sin el, ningun negocio ve su bandeja. Idempotente y a prueba de desorden por la {@code version}: solo pisa una mayor.
 * Lee desde el principio del tema la primera vez. Un sobre ilegible se rechaza y va a la cola muerta;
 * con la base caida se reintenta sin tope ({@link ReintentoDeMiembros}). Uno que se entiende y no se puede aplicar deja ese
 * acceso sin verificar (negado) hasta que se aplique.
 */
@Component
public class ConsumidorDeMiembrosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeMiembrosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    static final String TEMA = "aportaya.publicidad.miembro_de_socio_actualizado";

    private final MiembrosDelSocioPorReplica miembros;
    private final Reloj reloj;

    private final Counter sinMarcar;

    public ConsumidorDeMiembrosKafka(MiembrosDelSocioPorReplica miembros, Reloj reloj, MeterRegistry metricas) {
        this.miembros = miembros;
        // Nace en cero: el primer caso ya se ve como un aumento (ALR-62).
        this.sinMarcar = metricas.counter("aportaya.chat.accesos.sin.marcar");
        this.reloj = reloj;
    }

    @KafkaListener(
            // El texto y no una constante: scripts/listar_topicos.py lee este literal para crear tambien su .DLT.
            topics = "aportaya.publicidad.miembro_de_socio_actualizado",
            groupId = "conversaciones-miembros-de-socio",
            properties = {"auto.offset.reset=earliest"})
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si cambio la replica. */
    public boolean procesar(String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo == null ? "" : cuerpo);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("miembro_de_socio_actualizado ilegible", ilegible);
        }
        JsonNode numero = e.path("version");
        if (!e.path("activo").isBoolean()
                || !numero.isIntegralNumber()
                || !numero.canConvertToLong()
                || numero.asLong() < 0) {
            throw new IllegalArgumentException("miembro_de_socio_actualizado sin activo o con version invalida");
        }
        UUID socio = UUID.fromString(e.path("socioId").asText());
        UUID usuario = UUID.fromString(e.path("usuarioId").asText());
        boolean activo = e.path("activo").asBoolean();
        long version = e.path("version").asLong();
        boolean cambio;
        try {
            cambio = miembros.aplicar(
                    socio,
                    usuario,
                    RolDeSocio.valueOf(e.path("rol").asText()),
                    activo,
                    version,
                    reloj.ahora().atOffset(ZoneOffset.UTC));
        } catch (RuntimeException falla) {
            throw sinVerificar(socio, usuario, version, falla);
        }
        BITACORA.info("miembro del socio {} version {} -> {}", socio, version, cambio);
        return cambio;
    }

    /**
     * El aviso se entendio y no se pudo aplicar: hasta que se aplique, esa persona no entra a ese negocio. Devuelve la falla
     * con la que el aviso sigue su camino. Con la base caida no hay nada que marcar: se reintenta.
     */
    private RuntimeException sinVerificar(UUID socio, UUID usuario, long version, RuntimeException falla) {
        if (ReintentoDeMiembros.porqueLaBaseNoEsta(falla)) {
            return falla;
        }
        try {
            if (miembros.sinVerificar(socio, usuario, version, reloj.ahora().atOffset(ZoneOffset.UTC))) {
                BITACORA.error("miembro del socio {} version {} sin aplicar: acceso sin verificar", socio, version);
            } else {
                BITACORA.error("miembro del socio {} version {} sin aplicar: ya habia una posterior", socio, version);
            }
            return falla;
        } catch (RuntimeException tampoco) {
            if (noExisteLaPersona(tampoco)) {
                BITACORA.error("miembro del socio {} version {} sin aplicar: no hay a quien negar", socio, version);
                return falla;
            }
            // Sin marca, el acceso sigue como estaba: se insiste (ReintentoDeMiembros) y suena su alarma.
            BITACORA.error("miembro del socio {} version {} sin aplicar ni marcar", socio, version, tampoco);
            sinMarcar.increment();
            return new AccesoSinMarcar(falla);
        }
    }

    /** La clave foranea de la persona: si no existe no tiene acceso, e insistir trabaria a los que siguen sin fin. */
    private static boolean noExisteLaPersona(Throwable falla) {
        for (Throwable t = falla; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql && "23503".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /** La falla original va aparte y no como causa: asi no la trata como ilegible quien clasifica por causas. */
    static final class AccesoSinMarcar extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private AccesoSinMarcar(Throwable falla) {
            super("un cambio de acceso no se pudo aplicar ni marcar");
            addSuppressed(falla);
        }
    }
}
