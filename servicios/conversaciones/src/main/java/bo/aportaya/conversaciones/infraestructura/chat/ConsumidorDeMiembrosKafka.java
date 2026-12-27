package bo.aportaya.conversaciones.infraestructura.chat;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

    public ConsumidorDeMiembrosKafka(MiembrosDelSocioPorReplica miembros, Reloj reloj) {
        this.miembros = miembros;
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
        if (!e.path("activo").isBoolean() || !e.path("version").isIntegralNumber()) {
            throw new IllegalArgumentException("miembro_de_socio_actualizado sin activo o version");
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
            throw sinVerificar(socio, usuario, activo, version, falla);
        }
        BITACORA.info("miembro del socio {} version {} -> {}", socio, version, cambio);
        return cambio;
    }

    /**
     * El aviso se entendio y no se pudo aplicar: hasta que se aplique, esa persona no entra a ese negocio. Devuelve la falla
     * con la que el aviso sigue su camino. Con la base caida no hay nada que marcar: se reintenta.
     */
    private RuntimeException sinVerificar(
            UUID socio, UUID usuario, boolean activo, long version, RuntimeException falla) {
        if (ReintentoDeMiembros.porqueLaBaseNoEsta(falla)) {
            return falla;
        }
        try {
            miembros.sinVerificar(socio, usuario, version);
            BITACORA.error("miembro del socio {} version {} sin aplicar: acceso sin verificar", socio, version);
            return falla;
        } catch (RuntimeException tampoco) {
            BITACORA.error("miembro del socio {} version {} sin aplicar ni marcar", socio, version, tampoco);
            // Una baja no puede quedar sin efecto: se insiste (ReintentoDeMiembros). Un alta puede esperar su
            // reproceso.
            return activo ? falla : new BajaSinAplicar(falla);
        }
    }

    /** La falla original va aparte y no como causa: asi no la trata como ilegible quien clasifica por causas. */
    static final class BajaSinAplicar extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private BajaSinAplicar(Throwable falla) {
            super("una baja de miembro no se pudo aplicar ni marcar");
            addSuppressed(falla);
        }
    }
}
