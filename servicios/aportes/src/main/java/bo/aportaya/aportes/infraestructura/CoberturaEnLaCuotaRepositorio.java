package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Lo que el fondo del grupo escribe en las cuotas (ADR-056, modelo A). */
@Component
public class CoberturaEnLaCuotaRepositorio {

    public static final String REPOSICION = "REPOSICION_COBERTURA";
    public static final String APORTE_AL_FONDO = "APORTE_FONDO_GARANTIA";

    /** La precondicion va en la escritura: {@code false} si la cuota cambio desde que se leyo. */
    public boolean cubrir(DSLContext dsl, UUID obligacionId, Dinero monto, String estado, int versionLeida) {
        var cubierto = DSL.field("monto_cubierto_garantia", BigDecimal.class);
        return dsl.update(DSL.table(DSL.name("aportes", "obligacion_aporte")))
                        .set(cubierto, cubierto.plus(monto.monto()))
                        .set(DSL.field("estado", String.class), estado)
                        .set(DSL.field("version", Integer.class), versionLeida + 1)
                        .where(DSL.field("id", UUID.class).eq(obligacionId))
                        .and(DSL.field("version", Integer.class).eq(versionLeida))
                        .execute()
                == 1;
    }

    /** Lo que el moroso le debe ahora al fondo, como cuota propia que cuelga de la que se cubrio. Ya es exigible. */
    public UUID crearReposicion(DSLContext dsl, Obligacion origen, Dinero monto, LocalDate hoy) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("aportes", "obligacion_aporte")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("grupo_id", UUID.class), origen.grupoId())
                .set(DSL.field("periodo_id", UUID.class), origen.periodoId())
                .set(DSL.field("cupo_id", UUID.class), origen.cupoId())
                .set(DSL.field("participante_id", UUID.class), origen.participanteId())
                .set(DSL.field("obligacion_origen_id", UUID.class), origen.id())
                .set(DSL.field("tipo", String.class), REPOSICION)
                .set(DSL.field("monto_esperado", BigDecimal.class), monto.monto())
                .set(DSL.field("moneda", String.class), monto.moneda().name())
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("fecha_vencimiento", LocalDate.class), hoy)
                .set(DSL.field("fecha_fin_gracia", LocalDate.class), hoy)
                .set(DSL.field("dias_mora", Short.class), (short) 0)
                .execute();
        return id;
    }

    /** La cuota que el fondo cubrio y de la que cuelga esta reposicion; vacio si no es una reposicion. */
    public Optional<UUID> cuotaQueSeCubrio(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchOptional(
                        "SELECT obligacion_origen_id FROM aportes.obligacion_aporte WHERE id = ? AND tipo = ?",
                        obligacionId,
                        REPOSICION)
                .map(f -> f.get(0, UUID.class));
    }

    /** La reposicion que cuelga de una cuota cubierta. */
    public Optional<UUID> reposicionDe(DSLContext dsl, UUID cuotaId) {
        return dsl.fetchOptional(
                        "SELECT id FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ? AND tipo = ?",
                        cuotaId,
                        REPOSICION)
                .map(f -> f.get(0, UUID.class));
    }

    /** El concepto aparte del aporte al fondo; {@code false} si esa cuota del fondo ya existia. */
    public boolean crearAporteAlFondo(
            DSLContext dsl,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            Dinero monto,
            LocalDate vence,
            LocalDate finDeGracia) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "aporte-al-fondo:" + periodoId + cupoId);
        if (!dsl.fetch(
                        "SELECT 1 FROM aportes.obligacion_aporte WHERE periodo_id = ? AND cupo_id = ? AND tipo = ?",
                        periodoId,
                        cupoId,
                        APORTE_AL_FONDO)
                .isEmpty()) {
            return false;
        }
        dsl.insertInto(DSL.table(DSL.name("aportes", "obligacion_aporte")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("grupo_id", UUID.class), grupoId)
                .set(DSL.field("periodo_id", UUID.class), periodoId)
                .set(DSL.field("cupo_id", UUID.class), cupoId)
                .set(DSL.field("participante_id", UUID.class), participanteId)
                .set(DSL.field("tipo", String.class), APORTE_AL_FONDO)
                .set(DSL.field("monto_esperado", BigDecimal.class), monto.monto())
                .set(DSL.field("moneda", String.class), monto.moneda().name())
                .set(DSL.field("estado", String.class), "PENDIENTE")
                .set(DSL.field("fecha_vencimiento", LocalDate.class), vence)
                .set(DSL.field("fecha_fin_gracia", LocalDate.class), finDeGracia)
                .set(DSL.field("dias_mora", Short.class), (short) 0)
                .execute();
        return true;
    }

    public Optional<String> tipoDe(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchOptional("SELECT tipo FROM aportes.obligacion_aporte WHERE id = ?", obligacionId)
                .map(f -> f.get(0, String.class));
    }
}
