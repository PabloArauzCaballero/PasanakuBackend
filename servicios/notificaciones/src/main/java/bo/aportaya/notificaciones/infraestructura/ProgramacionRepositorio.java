package bo.aportaya.notificaciones.infraestructura;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * {@code programacion_recordatorio}: la escalera que definio el grupo.
 *
 * <p>Un grupo sin programacion propia no se queda sin avisos: hereda las filas con
 * {@code grupo_id IS NULL}, que son las obligatorias de la plataforma. Por eso la
 * consulta trae las dos y deja que el caso de uso decida.
 */
@Component
public class ProgramacionRepositorio {

    public List<Escalon> para(DSLContext dsl, Optional<UUID> grupoId) {
        var deGrupo = grupoId.map(g -> DSL.field("grupo_id", UUID.class)
                        .eq(g)
                        .or(DSL.field("grupo_id").isNull()))
                .orElse(DSL.field("grupo_id").isNull());
        return activasQue(dsl, deGrupo);
    }

    /** Todas las filas activas, de cualquier grupo: para revisarlas antes de que llegue su dia. */
    public List<Escalon> activas(DSLContext dsl) {
        return activasQue(dsl, DSL.noCondition());
    }

    private List<Escalon> activasQue(DSLContext dsl, Condition alcance) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("evento_id", UUID.class),
                        DSL.field("desfase_dias", Short.class),
                        DSL.field("max_repeticiones", Short.class),
                        DSL.field("grupo_id", UUID.class),
                        DSL.field("hora_envio", LocalTime.class),
                        DSL.field("repetir_cada", Short.class),
                        DSL.field("condicion", String.class),
                        DSL.field(
                                        "(SELECT e.tipo FROM notificaciones.evento_notificable e WHERE e.id ="
                                                + " programacion_recordatorio.evento_id)",
                                        String.class)
                                .as("tipo"))
                .from(DSL.table(DSL.name("notificaciones", "programacion_recordatorio")))
                .where(DSL.field("activa", Boolean.class).isTrue())
                .and(alcance)
                // El escalon propio del grupo gana sobre el heredado: se ordena para
                // que el especifico venga primero.
                .orderBy(
                        DSL.field("grupo_id").desc().nullsLast(),
                        DSL.field("desfase_dias").asc())
                .fetch(fila -> new Escalon(
                        fila.get("id", UUID.class),
                        fila.get("evento_id", UUID.class),
                        fila.get("desfase_dias", Short.class),
                        fila.get("max_repeticiones", Short.class),
                        fila.get("grupo_id", UUID.class) != null,
                        fila.get("hora_envio", LocalTime.class),
                        fila.get("repetir_cada", Short.class),
                        fila.get("condicion", String.class),
                        fila.get("tipo", String.class)));
    }

    /**
     * D-16 · el menor y el mayor desfase activo de TODA la escalera (de cualquier grupo y la heredada): con eso el
     * trabajo de recordatorios sabe que vencimientos pedirle a aportes. Vacio si no hay ninguna fila activa.
     */
    public Optional<int[]> rango(DSLContext dsl) {
        var fila = dsl.select(
                        DSL.min(DSL.field("desfase_dias", Short.class)),
                        DSL.max(DSL.field("desfase_dias", Short.class)))
                .from(DSL.table(DSL.name("notificaciones", "programacion_recordatorio")))
                .where(DSL.field("activa", Boolean.class).isTrue())
                .fetchOne();
        if (fila == null || fila.value1() == null) {
            return Optional.empty();
        }
        return Optional.of(new int[] {fila.value1(), fila.value2()});
    }

    public record Escalon(
            UUID id,
            UUID eventoId,
            short desfaseDias,
            short maxRepeticiones,
            boolean esDelGrupo,
            LocalTime horaEnvio,
            Short repetirCada,
            String condicion,
            String tipoDeEvento) {}
}
