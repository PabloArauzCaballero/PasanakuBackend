package bo.aportaya.conversaciones.infraestructura.tiempo_real;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Lectura del feed {@code evento_conversacion} (append-only) con el mensaje de cada {@code MENSAJE_NUEVO}. */
@Component
public class FeedRepositorio {

    public Optional<Cabecera> cabecera(DSLContext dsl, UUID conversacionId) {
        Record fila = dsl.fetchOne(
                """
                SELECT cliente_id, socio_comercial_id, ultima_version, ultima_secuencia
                FROM conversaciones.conversacion WHERE id = ?
                """,
                conversacionId);
        return Optional.ofNullable(fila)
                .map(f -> new Cabecera(
                        f.get(0, UUID.class), f.get(1, UUID.class), f.get(2, Long.class), f.get(3, Long.class)));
    }

    /** El evento siguiente a {@code desde}, para saber si sigue dentro de la ventana del feed. */
    public Optional<OffsetDateTime> ocurridoDe(DSLContext dsl, UUID conversacionId, long version) {
        Record fila = dsl.fetchOne(
                "SELECT ocurrido_en FROM conversaciones.evento_conversacion WHERE conversacion_id = ? AND version = ?",
                conversacionId,
                version);
        return Optional.ofNullable(fila).map(f -> f.get(0, OffsetDateTime.class));
    }

    /** Los eventos con {@code version > desde}, en orden, hasta {@code limite}, con su mensaje si lo tienen. */
    public List<Fila> desde(DSLContext dsl, UUID conversacionId, long desde, int limite) {
        return dsl.fetch(
                        """
                        SELECT e.version, e.tipo, e.mensaje_chat_id, e.datos::text, e.ocurrido_en,
                               m.secuencia, m.autor_id, m.lado, m.id_cliente, m.tipo, m.texto, m.latitud, m.longitud,
                               m.etiqueta_ubicacion, m.estado_moderacion, m.borrado_para_todos_en,
                               m.contenido_purgado_en, m.enviado_en
                          FROM conversaciones.evento_conversacion e
                          LEFT JOIN conversaciones.mensaje_chat m ON m.id = e.mensaje_chat_id
                         WHERE e.conversacion_id = ? AND e.version > ?
                         ORDER BY e.version
                         LIMIT ?
                        """,
                        conversacionId,
                        desde,
                        limite)
                .map(FeedRepositorio::fila);
    }

    public Optional<Fila> una(DSLContext dsl, UUID conversacionId, long version) {
        List<Fila> filas = desde(dsl, conversacionId, version - 1, 1);
        return filas.isEmpty() || filas.get(0).version() != version ? Optional.empty() : Optional.of(filas.get(0));
    }

    private static Fila fila(Record r) {
        UUID mensajeId = r.get(2, UUID.class);
        Mensaje mensaje = mensajeId == null || r.get(5) == null
                ? null
                : new Mensaje(
                        mensajeId,
                        r.get(5, Long.class),
                        r.get(6, UUID.class),
                        r.get(7, String.class),
                        r.get(8, UUID.class),
                        r.get(9, String.class),
                        r.get(10, String.class),
                        r.get(11, BigDecimal.class),
                        r.get(12, BigDecimal.class),
                        r.get(13, String.class),
                        r.get(14, String.class),
                        r.get(15, OffsetDateTime.class) != null,
                        r.get(16, OffsetDateTime.class) != null,
                        r.get(17, OffsetDateTime.class));
        return new Fila(
                r.get(0, Long.class),
                r.get(1, String.class),
                mensajeId,
                r.get(3, String.class),
                r.get(4, OffsetDateTime.class),
                mensaje);
    }

    public record Cabecera(UUID clienteId, UUID socioId, long ultimaVersion, long ultimaSecuencia) {}

    public record Fila(
            long version, String tipo, UUID mensajeId, String datosJson, OffsetDateTime ocurridoEn, Mensaje mensaje) {}

    public record Mensaje(
            UUID id,
            long secuencia,
            UUID autorId,
            String lado,
            UUID idCliente,
            String tipo,
            String texto,
            BigDecimal latitud,
            BigDecimal longitud,
            String etiquetaUbicacion,
            String estadoModeracion,
            boolean borradoParaTodos,
            boolean purgado,
            OffsetDateTime enviadoEn) {}
}
