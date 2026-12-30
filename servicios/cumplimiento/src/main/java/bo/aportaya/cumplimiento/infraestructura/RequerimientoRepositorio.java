package bo.aportaya.cumplimiento.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code requerimiento_autoridad}.
 *
 * <p>**El plazo se guarda y no se recalcula.** Un oficio con cinco dias tiene cinco
 * dias desde que llego, no desde que alguien lo abrio; recalcularlo al consultar es
 * regalarse tiempo que la autoridad no dio.
 *
 * <p>Y **no se actua sin el documento y su hash**: entregar informacion de una persona
 * porque alguien dijo por telefono que habia un oficio es exactamente lo que la reserva
 * de datos existe para impedir.
 */
@Component
public class RequerimientoRepositorio {

    public Optional<UUID> porNumeroDeOficio(DSLContext dsl, String numero) {
        return dsl.select(DSL.field("id", UUID.class))
                .from(DSL.table(DSL.name("cumplimiento", "requerimiento_autoridad")))
                .where(DSL.field("numero_oficio", String.class).eq(numero))
                .fetchOptional(f -> f.get("id", UUID.class));
    }

    public UUID registrar(
            DSLContext dsl,
            UUID usuarioAfectadoId,
            String autoridad,
            String numeroOficio,
            OffsetDateTime recepcion,
            OffsetDateTime plazoRespuesta,
            String alcance,
            String documentoUrl,
            String hashDocumento,
            UUID registradoPor) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("cumplimiento", "requerimiento_autoridad")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_afectado_id", UUID.class), usuarioAfectadoId)
                .set(DSL.field("autoridad", String.class), autoridad)
                .set(DSL.field("numero_oficio", String.class), numeroOficio)
                .set(DSL.field("fecha_recepcion", OffsetDateTime.class), recepcion)
                .set(DSL.field("plazo_respuesta", OffsetDateTime.class), plazoRespuesta)
                .set(DSL.field("alcance", String.class), alcance)
                .set(DSL.field("documento_url", String.class), documentoUrl)
                .set(DSL.field("hash_documento", String.class), hashDocumento)
                .set(DSL.field("estado", String.class), "RECIBIDO")
                .set(DSL.field("registrado_por", UUID.class), registradoPor)
                .execute();
        return id;
    }

    public boolean anotarBloqueo(DSLContext dsl, UUID requerimientoId, UUID bloqueoSaldoId) {
        // Un oficio ya respondido o archivado no vuelve a abrirse por anotarle su bloqueo.
        return dsl.execute(
                        """
                        UPDATE cumplimiento.requerimiento_autoridad
                           SET bloqueo_saldo_id = ?,
                               estado = CASE WHEN estado IN ('RESPONDIDO', 'ARCHIVADO') THEN estado ELSE 'EN_PROCESO' END
                         WHERE id = ?
                        """,
                        bloqueoSaldoId,
                        requerimientoId)
                == 1;
    }

    /** Deja la respuesta lista para que otra persona la apruebe. Prepararla de nuevo reemplaza la anterior y su firma. */
    public boolean preparar(
            DSLContext dsl,
            UUID requerimientoId,
            UUID quien,
            String respuestaUrl,
            String hashRespuesta,
            OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.requerimiento_autoridad
                           SET estado = 'EN_PROCESO', respuesta_url = ?, hash_respuesta = ?, preparada_por = ?,
                               preparada_en = ?::timestamptz
                         WHERE id = ? AND estado NOT IN ('RESPONDIDO', 'ARCHIVADO')
                        """,
                        respuestaUrl,
                        hashRespuesta,
                        quien,
                        ahora,
                        requerimientoId)
                == 1;
    }

    /**
     * La respuesta sale: solo si siguen siendo el enlace y la huella que vio quien aprueba, y no la preparo esa misma persona
     * (R-UIF-15).
     */
    public boolean aprobar(
            DSLContext dsl,
            UUID requerimientoId,
            UUID quien,
            String respuestaUrl,
            String hashRespuesta,
            OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.requerimiento_autoridad
                           SET estado = 'RESPONDIDO', respondido_por = ?, respondido_en = ?::timestamptz
                         WHERE id = ? AND estado NOT IN ('RESPONDIDO', 'ARCHIVADO')
                           AND respuesta_url = ? AND hash_respuesta = ? AND preparada_por <> ?
                        """,
                        quien,
                        ahora,
                        requerimientoId,
                        respuestaUrl,
                        hashRespuesta,
                        quien)
                == 1;
    }

    /** Oficios con plazo vencido sin respuesta. Se responde igual, y se abre hallazgo. */
    public List<Vencido> vencidosSinResponder(DSLContext dsl, OffsetDateTime corte) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("numero_oficio", String.class),
                        DSL.field("autoridad", String.class),
                        DSL.field("plazo_respuesta", OffsetDateTime.class))
                .from(DSL.table(DSL.name("cumplimiento", "requerimiento_autoridad")))
                .where(DSL.field("respondido_en", OffsetDateTime.class)
                        .isNull()
                        .and(DSL.field("plazo_respuesta", OffsetDateTime.class).lt(corte))
                        .and(DSL.field("estado", String.class).ne("ARCHIVADO")))
                .fetch(f -> new Vencido(
                        f.get("id", UUID.class),
                        f.get("numero_oficio", String.class),
                        f.get("autoridad", String.class),
                        f.get("plazo_respuesta", OffsetDateTime.class)));
    }

    public record Vencido(UUID id, String numeroOficio, String autoridad, OffsetDateTime plazo) {}
}
