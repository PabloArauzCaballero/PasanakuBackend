package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio.Expediente;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Los expedientes de UNA persona. Todas las consultas llevan su {@code usuario_id}: la politica de fila es la segunda barrera. */
@Component
public class LecturaDeMisExpedientes {

    private static final Table<?> REGISTRO = DSL.table(DSL.name("garantia", "registro_incumplimiento"));

    private final ExpedienteRepositorio expedientes;

    public LecturaDeMisExpedientes(ExpedienteRepositorio expedientes) {
        this.expedientes = expedientes;
    }

    /** Del mas nuevo al mas viejo, con desempate estable por id. */
    public List<Expediente> pagina(DSLContext dsl, UUID usuarioId, int limite, int desplazamiento) {
        return dsl.select(expedientes.campos())
                .from(REGISTRO)
                .where(de(usuarioId))
                .orderBy(DSL.field("notificado_en").desc(), DSL.field("id").desc())
                .limit(limite)
                .offset(desplazamiento)
                .fetch(expedientes::aExpediente);
    }

    public long contar(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchCount(REGISTRO, de(usuarioId));
    }

    public Optional<Expediente> uno(DSLContext dsl, UUID expedienteId, UUID usuarioId) {
        return dsl.select(expedientes.campos())
                .from(REGISTRO)
                .where(de(usuarioId).and(DSL.field("id", UUID.class).eq(expedienteId)))
                .fetchOptional(expedientes::aExpediente);
    }

    /** La apelacion del expediente, con lo que se escribio y lo que se contesto. No trae quien la resolvio. */
    public Optional<VistaApelacion> apelacion(DSLContext dsl, UUID expedienteId) {
        var a = DSL.table(DSL.name("garantia", "apelacion_sancion")).as("a");
        var s = DSL.table(DSL.name("garantia", "sancion")).as("s");
        return dsl.select(
                        DSL.field(DSL.name("a", "estado"), String.class),
                        DSL.field(DSL.name("a", "argumento"), String.class),
                        DSL.field(DSL.name("a", "presentada_en"), OffsetDateTime.class),
                        DSL.field(DSL.name("a", "fecha_limite_resolucion"), OffsetDateTime.class),
                        DSL.field(DSL.name("a", "resolucion"), String.class),
                        DSL.field(DSL.name("a", "resuelta_en"), OffsetDateTime.class))
                .from(a)
                .join(s)
                .on(DSL.field(DSL.name("s", "id"), UUID.class).eq(DSL.field(DSL.name("a", "sancion_id"), UUID.class)))
                .where(DSL.field(DSL.name("s", "registro_id"), UUID.class).eq(expedienteId))
                .orderBy(DSL.field(DSL.name("a", "presentada_en")).desc())
                .limit(1)
                .fetchOptional(f -> new VistaApelacion(
                        f.get(0, String.class),
                        f.get(1, String.class),
                        f.get(2, OffsetDateTime.class),
                        f.get(3, OffsetDateTime.class),
                        f.get(4, String.class),
                        f.get(5, OffsetDateTime.class)));
    }

    private static Condition de(UUID usuarioId) {
        return DSL.field("usuario_id", UUID.class)
                .eq(usuarioId)
                .and(ExpedientesConfirmados.CONFIRMADO)
                .and(ExpedientesConfirmados.SIN_ANULAR_ANTES);
    }

    public record VistaApelacion(
            String estado,
            String argumento,
            OffsetDateTime presentadaEn,
            OffsetDateTime resolverAntesDe,
            String resolucion,
            OffsetDateTime resueltaEn) {}
}
