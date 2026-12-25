package bo.aportaya.cumplimiento.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code cumplimiento.debida_diligencia}.
 *
 * <p>El trigger {@code tg_ddd_pep} vigila esta tabla en cada INSERT y UPDATE: si la
 * persona es PEP exige {@code tipo = 'REFORZADA'} y, para completarla, dos revisores
 * distintos. No se replica esa regla aca: se deja que la base la aplique y se
 * traduce su rechazo. Duplicarla en Java crearia dos verdades que pueden divergir.
 */
@Component
public class DiligenciaRepositorio {

    public Optional<Diligencia> vigenteDe(DSLContext dsl, UUID usuarioId) {
        Record fila = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("vence_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .orderBy(DSL.field("iniciada_en").desc())
                .limit(1)
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Diligencia(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("estado", String.class),
                        f.get("vence_en", OffsetDateTime.class)));
    }

    public UUID abrir(
            DSLContext dsl,
            UUID usuarioId,
            String tipo,
            String estado,
            String documentosRequeridos,
            String documentosRecibidos,
            OffsetDateTime iniciadaEn) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("tipo", String.class), tipo)
                .set(DSL.field("estado", String.class), estado)
                .set(DSL.field("documentos_requeridos", JSONB.class), JSONB.valueOf(documentosRequeridos))
                .set(DSL.field("documentos_recibidos", JSONB.class), JSONB.valueOf(documentosRecibidos))
                .set(DSL.field("iniciada_en", OffsetDateTime.class), iniciadaEn)
                .execute();
        return id;
    }

    /** Eleva el tipo de UNA diligencia (la vigente que se paso), no de todas las de la persona (REV-6 R6-09). El trigger valida el resultado. */
    public void elevarTipoDe(DSLContext dsl, UUID diligenciaId, String tipo) {
        dsl.update(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .set(DSL.field("tipo", String.class), tipo)
                .where(DSL.field("id", UUID.class).eq(diligenciaId))
                .execute();
    }

    /**
     * Completa la diligencia de quien NO es PEP: una sola firma, la del actor del token. El
     * {@code ck_ddd_cuatro_ojos} y el trigger {@code tg_ddd_pep} miran la fila resultante.
     */
    public void completar(DSLContext dsl, UUID diligenciaId, UUID aprobadaPor, OffsetDateTime momento) {
        dsl.update(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .set(DSL.field("estado", String.class), "COMPLETA")
                .set(DSL.field("aprobada_por", UUID.class), aprobadaPor)
                .set(DSL.field("completada_en", OffsetDateTime.class), momento)
                .where(DSL.field("id", UUID.class).eq(diligenciaId))
                .execute();
    }

    /** Primera firma de un PEP: la diligencia queda esperando a OTRA persona (R-UIF-10, {@code ck_ddd_pendiente_2da}). */
    public void esperarSegundaRevision(DSLContext dsl, UUID diligenciaId, UUID aprobadaPor) {
        dsl.update(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .set(DSL.field("estado", String.class), "PENDIENTE_2DA")
                .set(DSL.field("aprobada_por", UUID.class), aprobadaPor)
                .where(DSL.field("id", UUID.class).eq(diligenciaId))
                .execute();
    }

    /**
     * Segunda firma: completa la diligencia. Las dos firmas viven en la misma fila y el mismo UPDATE
     * deja {@code estado='COMPLETA'} con la segunda ya escrita, que es lo que R-UIF-10 exige.
     */
    public void completarConSegundaRevision(
            DSLContext dsl, UUID diligenciaId, UUID segundaRevisionPor, OffsetDateTime momento) {
        dsl.update(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .set(DSL.field("estado", String.class), "COMPLETA")
                .set(DSL.field("segunda_revision_por", UUID.class), segundaRevisionPor)
                .set(DSL.field("completada_en", OffsetDateTime.class), momento)
                .where(DSL.field("id", UUID.class).eq(diligenciaId))
                .execute();
    }

    /**
     * La ultima diligencia completa de cada persona, de a tramos por persona. Solo los niveles que tienen topes: CONTINUA es
     * seguimiento, no un nivel de billetera. El riesgo sale de la calificacion que abrio ese mismo cierre.
     *
     * <p>{@code aMano}: despues de aprobada cambio algo que hoy la frenaria —un caso abierto, otra diligencia sin aprobar o una
     * declaracion PEP—. No se eleva sola: la resuelve Cumplimiento.
     */
    public List<Completa> ultimasCompletas(DSLContext dsl, Optional<UUID> despuesDe, int cuantas) {
        return dsl.fetch(
                        """
                        SELECT d.id, d.usuario_id, d.tipo, d.completada_en, c.nivel AS nivel_riesgo,
                               EXISTS (SELECT 1 FROM cumplimiento.caso_investigacion_lft x
                                        WHERE x.usuario_id = d.usuario_id AND x.cerrado_en IS NULL)
                               OR EXISTS (SELECT 1 FROM cumplimiento.debida_diligencia x
                                           WHERE x.usuario_id = d.usuario_id AND x.id <> d.id AND x.estado <> 'COMPLETA'
                                             AND x.iniciada_en >= d.iniciada_en)
                               OR EXISTS (SELECT 1 FROM cumplimiento.declaracion_pep x
                                           WHERE x.usuario_id = d.usuario_id AND x.es_pep AND x.declarada_en > d.completada_en
                                             AND (x.hasta IS NULL OR x.hasta >= current_date)) AS a_mano
                          FROM (SELECT DISTINCT ON (usuario_id) id, usuario_id, tipo, iniciada_en, completada_en
                                  FROM cumplimiento.debida_diligencia
                                 WHERE estado = 'COMPLETA' AND completada_en IS NOT NULL
                                   AND tipo IN ('SIMPLIFICADA', 'ESTANDAR', 'AMPLIADA', 'REFORZADA')
                                   AND (?::uuid IS NULL OR usuario_id > ?::uuid)
                                 ORDER BY usuario_id, completada_en DESC, id
                                 LIMIT ?) d
                          LEFT JOIN LATERAL (
                                SELECT nivel FROM cumplimiento.calificacion_riesgo_cliente c
                                 WHERE c.usuario_id = d.usuario_id AND c.vigente_desde <= d.completada_en
                                 ORDER BY c.vigente_desde DESC LIMIT 1) c ON true
                         ORDER BY d.usuario_id
                        """,
                        despuesDe.orElse(null),
                        despuesDe.orElse(null),
                        cuantas)
                .map(f -> new Completa(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("tipo", String.class),
                        Optional.ofNullable(f.get("nivel_riesgo", String.class)).orElse("MEDIO"),
                        f.get("completada_en", OffsetDateTime.class),
                        f.get("a_mano", Boolean.class)));
    }

    public record Completa(
            UUID id, UUID usuarioId, String nivel, String riesgo, OffsetDateTime completadaEn, boolean aMano) {}

    /** Lee una diligencia para cambiarla (FOR UPDATE): dos segundas revisiones simultaneas no se pisan. */
    public Optional<ParaRevisar> paraRevisar(DSLContext dsl, UUID diligenciaId) {
        Record fila = dsl.select(
                        DSL.field("usuario_id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("estado", String.class),
                        DSL.field("aprobada_por", UUID.class),
                        DSL.field("segunda_revision_por", UUID.class))
                .from(DSL.table(DSL.name("cumplimiento", "debida_diligencia")))
                .where(DSL.field("id", UUID.class).eq(diligenciaId))
                .forUpdate()
                .fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new ParaRevisar(
                        f.get("usuario_id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("estado", String.class),
                        f.get("aprobada_por", UUID.class),
                        f.get("segunda_revision_por", UUID.class)));
    }

    public record ParaRevisar(UUID usuarioId, String tipo, String estado, UUID aprobadaPor, UUID segundaRevisionPor) {}

    public record Diligencia(UUID id, String tipo, String estado, OffsetDateTime venceEn) {}
}
