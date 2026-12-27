package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** H3.S7.M3 · lectura de los expedientes de atraso de un grupo (aparte de {@link ExpedienteRepositorio} por tamano). */
@Repository
public class ExpedientesDeAtrasoRepositorio {

    private final ExpedienteRepositorio expedientes;

    public ExpedientesDeAtrasoRepositorio(ExpedienteRepositorio expedientes) {
        this.expedientes = expedientes;
    }

    /** Los expedientes de atraso de aporte que apuntan a una obligacion, ordenados por obligacion (determinista). */
    public List<Expediente> deAtrasoDelGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.select(expedientes.campos())
                .from(DSL.table(DSL.name("garantia", "registro_incumplimiento")))
                .where(DSL.field("grupo_id", UUID.class).eq(grupoId))
                .and(DSL.field("obligacion_id", UUID.class).isNotNull())
                .and(DSL.field("tipo", String.class).in("APORTE_ATRASADO", "APORTE_IMPAGO", "APORTE_PARCIAL"))
                .and(ReemplazoDeExpedientes.SIN_REEMPLAZO)
                .and(ExpedientesConfirmados.CONFIRMADO)
                .orderBy(DSL.field("obligacion_id"), DSL.field("id"))
                .fetch(expedientes::aExpediente);
    }
}
