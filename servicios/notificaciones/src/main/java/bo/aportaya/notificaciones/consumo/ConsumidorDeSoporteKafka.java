package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion.EntradaDespacho;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Los avisos de soporte (ADR-075): a la persona, su bandeja y un push cuando le responden (CU-80, plantilla {@code
 * TICKET_ACTUALIZADO}); cuando un ticket pasa su plazo, un aviso en la campana del backoffice a quien lo tiene o, si
 * nadie lo tomo, uno solo para quienes traen {@link #PERMISO_DE_ATENCION} en su sesion.
 *
 * <p>Ninguno lleva el texto del ticket: solo su codigo. <b>Idempotente por {@code event_id}</b> y, si el mismo hecho
 * llega con otro, por una clave propia. La marca y el aviso van en una transaccion, como en
 * {@link ConsumidorDeMensajesDeChatKafka}.
 */
@Component
public class ConsumidorDeSoporteKafka {

    static final String RESPONDIDO = "conversaciones.ticket_respondido";
    static final String VENCIDO = "conversaciones.ticket_vencido";
    static final String EVENTO = "TICKET_ACTUALIZADO";
    static final String CONSUMIDOR = "notificaciones.soporte";
    /** El permiso y no los roles que lo tienen (ADR-095): si cambia quien atiende, el aviso lo sigue solo. */
    static final String PERMISO_DE_ATENCION = "TICKET_ATENDER";
    /** La bandeja primero: quien no tiene un telefono verificado igual se entera (D-15: una fila por hecho). */
    static final List<Canal> CANALES = List.of(Canal.IN_APP, Canal.PUSH);
    /** El proceso del sistema que avisa lo de soporte. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000001612");

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeSoporteKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Datos datos;
    private final NotificacionRepositorio notificaciones;
    private final CU80DespacharNotificacion cu80;
    private final AvisoInternoRepositorio internos;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final Consumidos consumidos = new Consumidos("notificaciones");

    public ConsumidorDeSoporteKafka(
            Datos datos,
            NotificacionRepositorio notificaciones,
            CU80DespacharNotificacion cu80,
            AvisoInternoRepositorio internos,
            Reloj reloj,
            PlatformTransactionManager transacciones) {
        this.datos = datos;
        this.notificaciones = notificaciones;
        this.cu80 = cu80;
        this.internos = internos;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    @KafkaListener(
            topics = "aportaya.conversaciones.ticket_respondido",
            groupId = "${spring.application.name}-soporte-respondido")
    public void alResponder(ConsumerRecord<String, String> mensaje) {
        JsonNode carga = leer(mensaje, RESPONDIDO);
        UUID persona = UUID.fromString(texto(carga, "personaId"));
        String clave = "soporte:" + texto(carga, "ticketId") + ":" + texto(carga, "secuencia") + ":" + persona + ":";
        String codigo = texto(carga, "codigo");
        String novedad = carga.path("novedad").asText();
        unaVez(mensaje, contexto -> {
            UUID evento = notificaciones
                    .eventoPorTipo(contexto.dsl(), EVENTO)
                    .orElseThrow(() -> new IllegalStateException(
                            "El catalogo no tiene el evento notificable " + EVENTO + " activo (semilla 15)"));
            for (Canal canal : CANALES) {
                cu80.despacharEn(
                        contexto.dsl(),
                        new EntradaDespacho(
                                evento,
                                persona,
                                canal.name(),
                                EVENTO + "_" + canal.name(),
                                variables(codigo, novedad, canal),
                                false,
                                clave + canal.name()),
                        contexto.sesion());
            }
        });
    }

    @KafkaListener(
            topics = "aportaya.conversaciones.ticket_vencido",
            groupId = "${spring.application.name}-soporte-vencido")
    public void alVencer(ConsumerRecord<String, String> mensaje) {
        JsonNode carga = leer(mensaje, VENCIDO);
        UUID ticket = UUID.fromString(texto(carga, "ticketId"));
        String codigo = texto(carga, "codigo");
        String operador = texto(carga, "operadorId");
        String clave = "vencido:" + ticket + ":" + texto(carga, "vencioEn");
        UUID usuario = operador.isEmpty() ? null : UUID.fromString(operador);
        unaVez(mensaje, contexto -> avisar(contexto.dsl(), clave, usuario, ticket, codigo));
    }

    /** Un reclamo de entrega (CU-162) no es una respuesta: lo que hace falta es que la persona conteste a tiempo. */
    private static Map<String, String> variables(String codigo, String novedad, Canal canal) {
        return "RECLAMO_DE_ENTREGA".equals(novedad)
                ? Map.of(
                        "codigo",
                        codigo,
                        "estado",
                        "esperar tu respuesta",
                        "detalle",
                        "Un negocio dice que ya te entregó una compra. Abrí la app para contestar.")
                : Map.of(
                        "codigo",
                        codigo,
                        "estado",
                        "respondido",
                        "detalle",
                        canal == Canal.IN_APP ? "Tocá para leerlo." : "Abrí la app para leerlo.");
    }

    private void avisar(DSLContext dsl, String clave, UUID usuario, UUID ticket, String codigo) {
        internos.crearUnaVez(
                dsl,
                clave,
                usuario,
                usuario == null ? PERMISO_DE_ATENCION : null,
                "Ticket de soporte vencido",
                usuario == null
                        ? codigo + " pasó su plazo y nadie lo tomó."
                        : codigo + " pasó su plazo y está a tu nombre.",
                "ALERTA",
                "/soporte/tickets/" + ticket,
                reloj.ahora().atOffset(ZoneOffset.UTC));
    }

    private record Contexto(DSLContext dsl, ContextoSesion sesion) {}

    private void unaVez(ConsumerRecord<String, String> mensaje, Consumer<Contexto> trabajo) {
        UUID eventoId = ConsumidorDeMensajesDeChatKafka.eventoId(mensaje);
        UUID correlacion = Traza.canonico(cabecera(mensaje, "correlation_id").orElse(null))
                .map(UUID::fromString)
                .orElseGet(UUID::randomUUID);
        ContextoSesion sistema = ContextoSesion.deSistema(PROCESO, new Traza(correlacion.toString()));
        transaccion.executeWithoutResult(estado -> datos.conContexto(sistema, dsl -> {
            if (consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                trabajo.accept(new Contexto(dsl, sistema));
                BITACORA.info("soporte: {} procesado", mensaje.topic());
            }
            return null;
        }));
    }

    private static JsonNode leer(ConsumerRecord<String, String> mensaje, String tipo) {
        if (!Optional.of(tipo).equals(cabecera(mensaje, "type"))) {
            throw new IllegalArgumentException("tipo inesperado en " + mensaje.topic());
        }
        try {
            return JSON.readTree(mensaje.value() == null ? "" : mensaje.value());
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException(tipo + " ilegible", ilegible);
        }
    }

    private static String texto(JsonNode carga, String campo) {
        JsonNode v = carga.get(campo);
        if (v == null || !v.isTextual()) {
            throw new IllegalArgumentException("falta el campo " + campo);
        }
        return v.asText();
    }

    private static Optional<String> cabecera(ConsumerRecord<String, String> mensaje, String nombre) {
        return Optional.ofNullable(mensaje.headers().lastHeader(nombre))
                .map(h -> h.value())
                .map(v -> new String(v, StandardCharsets.UTF_8));
    }
}
