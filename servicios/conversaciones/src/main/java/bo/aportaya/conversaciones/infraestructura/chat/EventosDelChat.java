package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.EVENTO_CONVERSACION;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.springframework.stereotype.Component;

/**
 * El feed de la conversacion ({@code evento_conversacion}, append-only) y los cuatro eventos de outbox de la Ola 3
 * (LOTES-OLA-3.md §Contratos), siempre en la MISMA transaccion que el cambio (regla 98.3.3). Ningun payload lleva
 * texto, ubicacion, nombre de archivo ni datos de contacto (regla 90.2.1): solo identificadores y estados.
 *
 * <p>Brecha L1-A3: las claves opcionales del contrato ({@code mensajeId?}, {@code publicacionOrigenId?}) viajan
 * siempre; ausente = cadena vacia, porque el extractor de esquemas solo lee {@code Map.of} (que no admite nulos).
 */
@Component
public class EventosDelChat {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final Outbox outbox = new Outbox("conversaciones");

    /** Una fila del feed. {@code datos}: identificadores y estados del cambio, nunca contenido. */
    public void registrar(
            DSLContext dsl,
            UUID conversacion,
            long version,
            String tipo,
            UUID mensaje,
            Map<String, Object> datos,
            OffsetDateTime ahora) {
        dsl.insertInto(EVENTO_CONVERSACION)
                .set(EVENTO_CONVERSACION.ID, UUID.randomUUID())
                .set(EVENTO_CONVERSACION.CONVERSACION_ID, conversacion)
                .set(EVENTO_CONVERSACION.VERSION, version)
                .set(EVENTO_CONVERSACION.TIPO, tipo)
                .set(EVENTO_CONVERSACION.MENSAJE_CHAT_ID, mensaje)
                .set(EVENTO_CONVERSACION.DATOS, JSONB.valueOf(comoJson(datos)))
                .set(EVENTO_CONVERSACION.OCURRIDO_EN, ahora)
                .execute();
    }

    /** {@code aportaya.conversaciones.evento_publicado}: lo consume el tiempo real (L2) para el fan-out. */
    public void publicado(
            DSLContext dsl,
            UUID conversacion,
            long version,
            String tipoEvento,
            UUID mensaje,
            UUID cliente,
            UUID socio,
            OffsetDateTime ahora,
            UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.evento_publicado",
                        "conversacion",
                        conversacion,
                        Map.of(
                                "conversacionId", conversacion.toString(),
                                "version", String.valueOf(version),
                                "tipoEvento", String.valueOf(tipoEvento),
                                "mensajeId", mensaje == null ? "" : mensaje.toString(),
                                "clienteId", cliente.toString(),
                                "socioId", socio.toString(),
                                "ocurridoEn", ahora.toString()),
                        correlacion));
    }

    /** {@code aportaya.conversaciones.mensaje_recibido}: el aviso push (L2 en notificaciones), sin texto ni nombre. */
    public void mensajeRecibido(
            DSLContext dsl,
            UUID conversacion,
            UUID mensaje,
            Lado ladoDestino,
            List<UUID> destinatarios,
            OffsetDateTime ahora,
            UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.mensaje_recibido",
                        "conversacion",
                        conversacion,
                        Map.of(
                                "conversacionId", conversacion.toString(),
                                "mensajeId", mensaje.toString(),
                                "ladoDestino", ladoDestino.name(),
                                "destinatarios",
                                        destinatarios.stream()
                                                .map(UUID::toString)
                                                .toList(),
                                "ocurridoEn", ahora.toString()),
                        correlacion));
    }

    /** {@code aportaya.conversaciones.conversacion_iniciada}: para analitica (Ola 2); nadie lo consume todavia. */
    public void conversacionIniciada(
            DSLContext dsl, UUID conversacion, UUID cliente, UUID socio, UUID publicacion, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.conversacion_iniciada",
                        "conversacion",
                        conversacion,
                        Map.of(
                                "conversacionId", conversacion.toString(),
                                "clienteId", cliente.toString(),
                                "socioId", socio.toString(),
                                "publicacionOrigenId", publicacion == null ? "" : publicacion.toString()),
                        correlacion));
    }

    /** {@code aportaya.conversaciones.mensaje_denunciado}: para el backoffice (H3.S5.M2); sin el detalle. */
    public void mensajeDenunciado(
            DSLContext dsl, UUID denuncia, UUID mensaje, UUID conversacion, String motivo, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.mensaje_denunciado",
                        "mensaje_chat",
                        mensaje,
                        Map.of(
                                "denunciaId", denuncia.toString(),
                                "mensajeId", mensaje.toString(),
                                "conversacionId", conversacion.toString(),
                                "motivo", String.valueOf(motivo)),
                        correlacion));
    }

    private static String comoJson(Map<String, Object> datos) {
        try {
            return JSON.writeValueAsString(datos);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("datos del evento ilegibles", e);
        }
    }
}
