package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.EstadoDelExpediente;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** R-GAR-30 · anular un expediente por error nuestro, y a cual se puede reemplazar. La base repite las dos condiciones. */
public final class ReemplazoDeExpedientes {

    /** Para una consulta sobre {@code garantia.registro_incumplimiento}: nadie lo reemplazo. */
    static final Condition SIN_REEMPLAZO = DSL.condition(
            "NOT EXISTS (SELECT 1 FROM garantia.registro_incumplimiento n WHERE n.reemplaza_a_id = registro_incumplimiento.id)");

    public void anular(
            DSLContext dsl,
            Expediente expediente,
            String estadoActual,
            MotivoDeAnulacion motivo,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("garantia", "historial_estado_incumplimiento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("registro_id", UUID.class), expediente.id())
                .set(DSL.field("estado_anterior", String.class), estadoActual)
                .set(DSL.field("estado_nuevo", String.class), EstadoDelExpediente.ANULADO_POR_ERROR)
                .set(DSL.field("motivo", String.class), motivo.enPalabras())
                .set(DSL.field("motivo_anulacion", String.class), motivo.name())
                .set(
                        DSL.field("monto_asociado", java.math.BigDecimal.class),
                        expediente.montoInvolucrado().monto())
                .set(DSL.field("es_automatico", Boolean.class), true)
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }

    /** Anulado por dos personas (R-GAR-32), sin motivo de lista cerrada. Retomarlo es abrir otro que lo reemplaza. */
    public void anularAMano(
            DSLContext dsl,
            Expediente expediente,
            String estadoActual,
            String motivo,
            UUID quien,
            OffsetDateTime ahora) {
        new ExpedienteRepositorio()
                .registrarTransicion(
                        dsl,
                        expediente.id(),
                        estadoActual,
                        EstadoDelExpediente.ANULADO_POR_ERROR,
                        motivo,
                        expediente.montoInvolucrado(),
                        quien,
                        false,
                        ahora);
    }

    /**
     * Lo ultimo de su historial es una anulacion: con motivo de lista cerrada la retoma cualquiera; la hecha a mano entre dos
     * personas solo una persona ({@code porPersona}), nunca el sistema por su cuenta, que la desharia. Los cerrados por
     * descargo o resolucion, y los anulados de antes sin motivo ni decision, no.
     */
    public boolean sePuedeReemplazar(DSLContext dsl, UUID expedienteId, boolean porPersona) {
        return !dsl.fetch(
                        """
                SELECT 1 FROM (SELECT estado_nuevo, motivo_anulacion FROM garantia.historial_estado_incumplimiento
                                WHERE registro_id = ? ORDER BY fecha_hora DESC, id DESC LIMIT 1) h
                 WHERE h.estado_nuevo = 'ANULADO_POR_ERROR'
                   AND (h.motivo_anulacion IS NOT NULL OR (?::boolean AND EXISTS (
                        SELECT 1 FROM garantia.propuesta_de_anulacion p
                          JOIN garantia.decision_de_anulacion d ON d.propuesta_de_anulacion_id = p.id
                         WHERE p.registro_id = ? AND d.decision = 'CONFIRMADA')))
                """,
                        expedienteId,
                        porPersona,
                        expedienteId)
                .isEmpty();
    }

    /** El expediente anulado al que este reemplaza: sus pruebas siguen a la vista. */
    public Optional<UUID> reemplazaA(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchOptional(
                        "SELECT reemplaza_a_id FROM garantia.registro_incumplimiento WHERE id = ?", expedienteId)
                .map(f -> f.get(0, UUID.class));
    }

    /** Cuantos hubo por esa cuota, contando los anulados: el que sigue lleva otro numero. */
    public int cuantosDe(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchCount(
                DSL.table(DSL.name("garantia", "registro_incumplimiento")),
                DSL.field("obligacion_id", UUID.class).eq(obligacionId));
    }

    /** Cuantos expedientes previos tiene el usuario, sin los anulados por error nuestro: define la reincidencia. */
    public int expedientesPreviosDe(DSLContext dsl, UUID usuarioId) {
        String propios =
                "usuario_id = ? AND id NOT IN (SELECT registro_id FROM garantia.historial_estado_incumplimiento"
                        + " WHERE estado_nuevo = 'ANULADO_POR_ERROR')";
        return dsl.fetchCount(
                DSL.table(DSL.name("garantia", "registro_incumplimiento")), DSL.condition(propios, usuarioId));
    }
}
