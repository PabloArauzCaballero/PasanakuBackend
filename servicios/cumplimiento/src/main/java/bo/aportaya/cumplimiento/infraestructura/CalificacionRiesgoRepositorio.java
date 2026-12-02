package bo.aportaya.cumplimiento.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Historico de {@code calificacion_riesgo_cliente}.
 *
 * <p>R-UIF-11 lo hace cumplir con un EXCLUDE sobre {@code tstzrange}: dos
 * calificaciones vigentes del mismo cliente **no pueden coexistir**. Por eso cerrar
 * la anterior y abrir la nueva van juntas, en la misma transaccion y en ese orden.
 * Al reves, el EXCLUDE rechaza y no hay reintento que lo salve.
 */
@Component
public class CalificacionRiesgoRepositorio {

    /**
     * La vigente, para CAMBIARLA dentro de esta transaccion (REV-6 R6-10). Dos cosas, porque cubren casos distintos:
     * <ul>
     *   <li>un candado consultivo por persona, que serializa tambien cuando todavia no hay vigente (dos primeras
     *       declaraciones simultaneas: sin fila no hay nada que FOR UPDATE pueda bloquear);
     *   <li>{@code FOR UPDATE} sobre la vigente, que bloquea a cualquiera que la cierre por otro camino.
     * </ul>
     * Lo usan CU-02 y CU-03: quien llega segundo espera y lee lo que dejo el primero, en vez de decidir con un dato
     * viejo (y bajar la diligencia que el otro acababa de subir) o chocar con el EXCLUDE. Muere con la transaccion.
     */
    public Optional<Calificacion> vigenteParaCambiar(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "calificacion_riesgo:" + usuarioId);
        return leerVigente(dsl, usuarioId, true);
    }

    public Optional<Calificacion> vigenteDe(DSLContext dsl, UUID usuarioId) {
        return leerVigente(dsl, usuarioId, false);
    }

    private Optional<Calificacion> leerVigente(DSLContext dsl, UUID usuarioId, boolean paraCambiar) {
        var consulta = dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("nivel", String.class),
                        DSL.field("nivel_dd_requerido", String.class),
                        DSL.field("periodicidad_revision_meses", Short.class),
                        DSL.field("proxima_revision", LocalDate.class),
                        DSL.field("vigente_desde", OffsetDateTime.class))
                .from(DSL.table(DSL.name("cumplimiento", "calificacion_riesgo_cliente")))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("vigente_hasta").isNull());
        Record fila = paraCambiar ? consulta.forUpdate().fetchOne() : consulta.fetchOne();
        return Optional.ofNullable(fila)
                .map(f -> new Calificacion(
                        f.get("id", UUID.class),
                        f.get("nivel", String.class),
                        f.get("nivel_dd_requerido", String.class),
                        f.get("periodicidad_revision_meses", Short.class),
                        f.get("proxima_revision", LocalDate.class),
                        f.get("vigente_desde", OffsetDateTime.class)));
    }

    /** Cierra la vigente. Su {@code vigente_hasta} queda escrito: el pasado se conserva. */
    public void cerrarVigente(DSLContext dsl, UUID usuarioId, OffsetDateTime momento) {
        dsl.update(DSL.table(DSL.name("cumplimiento", "calificacion_riesgo_cliente")))
                .set(DSL.field("vigente_hasta", OffsetDateTime.class), momento)
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("vigente_hasta").isNull())
                .execute();
    }

    public UUID calificar(
            DSLContext dsl,
            UUID usuarioId,
            String nivel,
            String nivelDdRequerido,
            int periodicidadMeses,
            BigDecimal puntaje,
            Optional<UUID> calificadoPor,
            String motivo,
            OffsetDateTime desde) {
        return calificar(
                dsl,
                usuarioId,
                nivel,
                nivelDdRequerido,
                periodicidadMeses,
                puntaje,
                calificadoPor,
                motivo,
                desde,
                desde.toLocalDate().plusMonths(periodicidadMeses));
    }

    /** Igual, con la proxima revision explicita: quien sube un riesgo no puede alejar una revision ya agendada. */
    public UUID calificar(
            DSLContext dsl,
            UUID usuarioId,
            String nivel,
            String nivelDdRequerido,
            int periodicidadMeses,
            BigDecimal puntaje,
            Optional<UUID> calificadoPor,
            String motivo,
            OffsetDateTime desde,
            LocalDate proximaRevision) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("cumplimiento", "calificacion_riesgo_cliente")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("nivel", String.class), nivel)
                .set(DSL.field("puntaje_total", BigDecimal.class), puntaje)
                .set(DSL.field("nivel_dd_requerido", String.class), nivelDdRequerido)
                .set(DSL.field("periodicidad_revision_meses", Short.class), (short) periodicidadMeses)
                .set(DSL.field("vigente_desde", OffsetDateTime.class), desde)
                .set(DSL.field("proxima_revision", LocalDate.class), proximaRevision)
                .set(DSL.field("calificado_por", UUID.class), calificadoPor.orElse(null))
                .set(DSL.field("es_automatica", Boolean.class), calificadoPor.isEmpty())
                .set(DSL.field("motivo_cambio", String.class), motivo)
                .execute();
        return id;
    }

    public record Calificacion(
            UUID id,
            String nivel,
            String nivelDdRequerido,
            short periodicidadMeses,
            LocalDate proximaRevision,
            OffsetDateTime vigenteDesde) {}

    /**
     * El instante con el que se cierra la vigente y se abre la siguiente, tomado DESPUES de {@link #vigenteParaCambiar}
     * (REV-6 R6-12). Quien espera el candado no puede usar la hora a la que llego: la vigente que abrio el otro empieza
     * despues, y cerrarla antes de su inicio viola {@code ex_calificacion_vigente} («range lower bound…», 500) y se
     * pierde la operacion. Nunca antes del inicio de la vigente, aunque el reloj de esta replica vaya atrasado.
     */
    public static OffsetDateTime instanteDeCambio(OffsetDateTime reloj, Optional<Calificacion> vigente) {
        return vigente.map(Calificacion::vigenteDesde)
                .filter(desde -> desde != null && desde.isAfter(reloj))
                .orElse(reloj);
    }
}
