package bo.aportaya.conversaciones.infraestructura.soporte;

import bo.aportaya.conversaciones.aplicacion.soporte.CU162AbrirReclamoDeEntrega;
import bo.aportaya.conversaciones.aplicacion.soporte.CU162AbrirReclamoDeEntrega.ReclamoNuevo;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Los tres eventos de publicidad sobre un reclamo de entrega (CU-162). Idempotente por {@code reclamoId}: repetido no abre
 * ni cierra de nuevo. Lee desde el principio la primera vez: un reclamo perdido es dinero retenido sin nadie mirando.
 * Lo ilegible se rechaza y va a la cola muerta; se registran identificadores, nunca el motivo ni el importe.
 */
@Component
public class ConsumidorDeReclamosDeEntregaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReclamosDeEntregaKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern IMPORTE = Pattern.compile("[0-9]{1,12}\\.[0-9]{2}");
    private static final Pattern MONEDA = Pattern.compile("[A-Z]{3}");
    private static final Pattern CAUSA = Pattern.compile("[A-Z_]{3,40}");
    private static final int LARGO_DEL_MOTIVO = 1000;

    private final CU162AbrirReclamoDeEntrega cu162;

    public ConsumidorDeReclamosDeEntregaKafka(CU162AbrirReclamoDeEntrega cu162) {
        this.cu162 = cu162;
    }

    @KafkaListener(
            topics = "aportaya.publicidad.reclamo_de_entrega_abierto", // literal: scripts/listar_topicos.py crea su DLT
            groupId = "conversaciones-reclamo-de-entrega-abierto",
            properties = {"auto.offset.reset=earliest"})
    public void alAbrir(ConsumerRecord<String, String> mensaje) {
        JsonNode e = leer(mensaje);
        String motivo = motivo(e);
        var nuevo = new ReclamoNuevo(
                id(e, "reclamoId"),
                id(e, "compraId"),
                id(e, "socioId"),
                id(e, "clienteId"),
                id(e, "abiertoPor"),
                motivo,
                new BigDecimal(conForma(e, "monto", IMPORTE)),
                conForma(e, "moneda", MONEDA),
                momento(e, "responderHasta"));
        exigir(!nuevo.clienteId().equals(nuevo.abiertoPor()), "abiertoPor");
        boolean abrio = cu162.abrir(nuevo, traza(mensaje));
        BITACORA.info("reclamo de entrega {}: {}", nuevo.reclamoId(), abrio ? "abierto" : "ya estaba");
    }

    @KafkaListener(
            topics = "aportaya.publicidad.reclamo_de_entrega_respondido", // literal: scripts/listar_topicos.py crea su
            // DLT
            groupId = "conversaciones-reclamo-de-entrega-respondido",
            properties = {"auto.offset.reset=earliest"})
    public void alResponder(ConsumerRecord<String, String> mensaje) {
        JsonNode e = leer(mensaje);
        UUID reclamo = id(e, "reclamoId");
        boolean entro = cu162.contestar(reclamo, motivo(e), traza(mensaje));
        BITACORA.info("reclamo de entrega {}: {}", reclamo, entro ? "respondido" : "respuesta repetida o tardia");
    }

    @KafkaListener(
            topics = "aportaya.publicidad.reclamo_de_entrega_cerrado", // literal: scripts/listar_topicos.py crea su DLT
            groupId = "conversaciones-reclamo-de-entrega-cerrado",
            properties = {"auto.offset.reset=earliest"})
    public void alCerrar(ConsumerRecord<String, String> mensaje) {
        JsonNode e = leer(mensaje);
        UUID reclamo = id(e, "reclamoId");
        boolean cerro = cu162.cerrar(reclamo, conForma(e, "causa", CAUSA), traza(mensaje));
        BITACORA.info("reclamo de entrega {}: {}", reclamo, cerro ? "cerrado" : "ya habia terminado");
    }

    private static JsonNode leer(ConsumerRecord<String, String> mensaje) {
        try {
            return JSON.readTree(mensaje.value() == null ? "" : mensaje.value());
        } catch (JsonProcessingException ilegible) {
            // Sin la causa: el mensaje de Jackson cita el cuerpo, y ahi va lo que escribio el negocio.
            throw new IllegalArgumentException("reclamo de entrega ilegible");
        }
    }

    private static String motivo(JsonNode e) {
        String motivo = texto(e, "motivo").strip();
        exigir(!motivo.isEmpty() && motivo.length() <= LARGO_DEL_MOTIVO, "motivo");
        return motivo;
    }

    private static OffsetDateTime momento(JsonNode e, String campo) {
        try {
            return OffsetDateTime.parse(texto(e, campo));
        } catch (DateTimeParseException mal) {
            throw new IllegalArgumentException("reclamo de entrega: falta o es invalido " + campo);
        }
    }

    private static UUID id(JsonNode e, String campo) {
        return UUID.fromString(texto(e, campo));
    }

    private static String conForma(JsonNode e, String campo, Pattern forma) {
        String v = texto(e, campo);
        exigir(forma.matcher(v).matches(), campo);
        return v;
    }

    private static String texto(JsonNode e, String campo) {
        JsonNode v = e.get(campo);
        exigir(v != null && v.isTextual(), campo);
        return v.asText();
    }

    private static void exigir(boolean cumple, String campo) {
        if (!cumple) {
            throw new IllegalArgumentException("reclamo de entrega: falta o es invalido " + campo);
        }
    }

    private static Traza traza(ConsumerRecord<String, String> mensaje) {
        var cabecera = mensaje.headers().lastHeader("correlation_id");
        return new Traza(Traza.canonico(cabecera == null ? null : new String(cabecera.value(), StandardCharsets.UTF_8))
                .orElseGet(() -> UUID.randomUUID().toString()));
    }
}
