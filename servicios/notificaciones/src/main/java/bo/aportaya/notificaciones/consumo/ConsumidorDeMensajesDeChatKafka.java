package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El push del chat (Ola 3, L2): escucha {@code aportaya.conversaciones.mensaje_recibido} y despacha CU-80 por PUSH con
 * la plantilla {@code CHAT_MENSAJE_NUEVO} a cada destinatario (maximo 20; los silenciados y bloqueados ya los excluyo
 * conversaciones). El aviso no lleva texto ni nombre (C4): la carga solo trae identificadores.
 *
 * <p><b>Idempotente por {@code event_id}</b> (ADR-018): la marca en {@code evento_consumido} y los despachos van en UNA
 * transaccion — o se avisa a todos y queda la marca, o nada. Ademas cada aviso lleva su clave de deduplicacion
 * ({@code chat:<mensajeId>:<destinatario>}): el mismo mensaje con otro {@code event_id} tampoco avisa dos veces.
 *
 * <p>La transaccion se abre aca y no en {@code aplicacion/} porque ese paquete esta fuera del lote L2; el trabajo lo hace
 * {@link CU80DespacharNotificacion#despacharEn}, que existe para que «el consumidor ya los abrio». Desvio declarado.
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.chat.habilitado", havingValue = "true", matchIfMissing = true)
public class ConsumidorDeMensajesDeChatKafka {

    static final String TIPO = "conversaciones.mensaje_recibido";
    static final String TEMA = "aportaya." + TIPO;
    static final String EVENTO = "CHAT_MENSAJE_NUEVO";
    static final String CONSUMIDOR = "notificaciones.chat_mensaje_recibido";
    /** El proceso del sistema que despacha los avisos del chat. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a11");

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeMensajesDeChatKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;
    private final TransactionTemplate transaccion;
    private final Consumidos consumidos = new Consumidos("notificaciones");
    private final int maximoDestinatarios;

    public ConsumidorDeMensajesDeChatKafka(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            PlatformTransactionManager transacciones,
            @Value("${aportaya.notificaciones.chat.max-destinatarios}") int maximoDestinatarios) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
        this.transaccion = new TransactionTemplate(transacciones);
        this.maximoDestinatarios = maximoDestinatarios;
    }

    @KafkaListener(topics = TEMA, groupId = "${spring.application.name}-chat")
    public void alRecibir(ConsumerRecord<String, String> mensaje) {
        procesar(eventoId(mensaje), correlacion(mensaje), leer(mensaje, maximoDestinatarios));
    }

    /** {@code true} si aviso; {@code false} si el evento ya se habia procesado. */
    public boolean procesar(UUID eventoId, UUID correlacion, MensajeRecibido recibido) {
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        Boolean procesado = transaccion.execute(estado -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false;
            }
            UUID evento = notificaciones
                    .eventoPorTipo(dsl, EVENTO)
                    .orElseThrow(() -> new IllegalStateException(
                            "El catalogo no tiene el evento notificable " + EVENTO + " activo (semilla 31)"));
            int avisados = 0;
            for (UUID destinatario : recibido.destinatarios()) {
                var salida = cu80.despacharEn(
                        dsl,
                        new EntradaDespacho(
                                evento,
                                destinatario,
                                Canal.PUSH.name(),
                                EVENTO + "_" + Canal.PUSH.name(),
                                Map.of(),
                                false,
                                "chat:" + recibido.mensajeId() + ":" + destinatario),
                        sistema);
                if (salida.envioId() != null) {
                    avisados++;
                }
            }
            BITACORA.info(
                    "chat: mensaje {} de la conversacion {}: {} de {} destinatarios con push",
                    recibido.mensajeId(),
                    recibido.conversacionId(),
                    avisados,
                    recibido.destinatarios().size());
            return true;
        }));
        return Boolean.TRUE.equals(procesado);
    }

    static MensajeRecibido leer(ConsumerRecord<String, String> mensaje, int maximoDestinatarios) {
        String tipo = cabecera(mensaje, "type");
        if (!TIPO.equals(tipo)) {
            throw new IllegalArgumentException("tipo inesperado: " + tipo);
        }
        if (mensaje.value() == null) {
            throw new IllegalArgumentException("mensaje_recibido sin carga");
        }
        try {
            JsonNode carga = JSON.readTree(mensaje.value());
            JsonNode lista = carga.get("destinatarios");
            if (lista == null || !lista.isArray()) {
                throw new IllegalArgumentException("mensaje_recibido sin destinatarios");
            }
            if (lista.size() > maximoDestinatarios) {
                throw new IllegalArgumentException(
                        "mensaje_recibido con mas de " + maximoDestinatarios + " destinatarios");
            }
            List<UUID> destinatarios = new ArrayList<>();
            lista.forEach(d -> destinatarios.add(UUID.fromString(d.asText())));
            return new MensajeRecibido(
                    UUID.fromString(texto(carga, "conversacionId")),
                    UUID.fromString(texto(carga, "mensajeId")),
                    texto(carga, "ladoDestino"),
                    List.copyOf(destinatarios));
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("mensaje_recibido ilegible", ilegible);
        }
    }

    static UUID eventoId(ConsumerRecord<String, String> mensaje) {
        return UUID.fromString(cabecera(mensaje, "event_id"));
    }

    private static UUID correlacion(ConsumerRecord<String, String> mensaje) {
        Header h = mensaje.headers().lastHeader("correlation_id");
        String valor = h == null || h.value() == null ? null : new String(h.value(), StandardCharsets.UTF_8);
        return Traza.canonico(valor).map(UUID::fromString).orElseGet(UUID::randomUUID);
    }

    private static String texto(JsonNode carga, String campo) {
        JsonNode v = carga.get(campo);
        if (v == null || !v.isTextual()) {
            throw new IllegalArgumentException("falta el campo " + campo);
        }
        return v.asText();
    }

    private static String cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        Header h = mensaje.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }

    /** La carga v1 de {@code mensaje_recibido} (LOTES-OLA-3.md): solo identificadores, nunca contenido. */
    public record MensajeRecibido(UUID conversacionId, UUID mensajeId, String ladoDestino, List<UUID> destinatarios) {}
}
