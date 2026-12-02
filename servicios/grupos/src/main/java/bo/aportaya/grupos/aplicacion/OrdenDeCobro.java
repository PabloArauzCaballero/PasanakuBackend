package bo.aportaya.grupos.aplicacion;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

/**
 * Como se decidio el orden de cobro del grupo.
 *
 * @param criterio {@code CALIFICACION} (ADR-059) o {@code SORTEO} (los grupos sorteados antes)
 * @param asignadoEn cuando se congelo la calificacion; nulo en un grupo sorteado
 * @param miCalificacion la de quien pregunta; nula si no es titular de un cupo con foto o si fue sorteo
 */
public record OrdenDeCobro(String criterio, OffsetDateTime asignadoEn, MiCalificacion miCalificacion) {
    public static final String CALIFICACION = "CALIFICACION";
    public static final String SORTEO = "SORTEO";

    /** Mi turno y la calificacion con que se decidio. Puntaje, version y fecha nulos sin historial. */
    public record MiCalificacion(
            int turno,
            boolean tieneHistorial,
            BigDecimal puntaje,
            String modeloVersion,
            OffsetDateTime calculadoEn,
            List<Factor> factores) {}

    public record Factor(String codigo, BigDecimal contribucion) {}

    /**
     * CU-137 · ADR-059 · Como se decidio el orden de cobro y, si fue por la calificacion, la de QUIEN PREGUNTA: su turno,
     * su puntaje congelado y los factores que lo explican. Nunca la de otro (regla 90.2.8): la foto se busca por el
     * participante de la sesion, asi que quien recibio un cupo por traspaso no ve la calificacion del titular anterior.
     * Nulo mientras el grupo no tiene turnos. Los grupos sorteados antes conservan su orden y dicen {@code SORTEO}.
     */
    static OrdenDeCobro de(DSLContext dsl, UUID grupoId, UUID participanteId) {
        var criterios = dsl.fetch("SELECT DISTINCT criterio_asignacion FROM grupos.turno WHERE grupo_id = ?", grupoId)
                .map(r -> r.get(0, String.class));
        if (criterios.isEmpty()) return null;
        if (!criterios.contains(CU137AsignarOrdenPorCalificacion.CRITERIO)) {
            return new OrdenDeCobro(OrdenDeCobro.SORTEO, null, null);
        }
        // Dato del GRUPO, no de la persona: el instante del inicio en el historial de estados, el mismo con que se
        // congelaron las fotos. Asi lo ve igual quien no es titular de ninguna foto (la RLS se la oculta; REV-11
        // R11-14).
        OffsetDateTime asignadoEn = dsl.fetchOne(
                        """
                        SELECT max(fecha_hora) FROM grupos.historial_estado_grupo
                         WHERE grupo_id = ? AND estado_anterior = 'ABIERTO_A_INSCRIPCION' AND estado_nuevo = 'CONFORMADO'
                        """,
                        grupoId)
                .get(0, OffsetDateTime.class);
        // Un participante con dos cupos tiene dos fotos iguales: se muestra la de su primer turno (REV-11 R11-07).
        Record mia = dsl.fetchOne(
                """
                SELECT id, orden_asignado, tiene_historial, puntaje, modelo_version, calculado_en
                  FROM grupos.calificacion_turno WHERE grupo_id = ? AND participante_id = ?
                 ORDER BY orden_asignado LIMIT 1
                """,
                grupoId,
                participanteId);
        if (mia == null) return new OrdenDeCobro(OrdenDeCobro.CALIFICACION, asignadoEn, null);
        List<OrdenDeCobro.Factor> factores = dsl.fetch(
                        """
                        SELECT f->>'codigo' AS codigo, (f->>'contribucion')::numeric(6,2) AS contribucion
                          FROM grupos.calificacion_turno ct, jsonb_array_elements(ct.factores) f
                         WHERE ct.id = ?
                         ORDER BY 1
                        """,
                        mia.get("id", UUID.class))
                .map(r -> new OrdenDeCobro.Factor(
                        r.get("codigo", String.class), r.get("contribucion", BigDecimal.class)));
        return new OrdenDeCobro(
                OrdenDeCobro.CALIFICACION,
                asignadoEn,
                new OrdenDeCobro.MiCalificacion(
                        mia.get("orden_asignado", Short.class).intValue(),
                        Boolean.TRUE.equals(mia.get("tiene_historial", Boolean.class)),
                        mia.get("puntaje", BigDecimal.class),
                        mia.get("modelo_version", String.class),
                        mia.get("calculado_en", OffsetDateTime.class),
                        factores));
    }
}
