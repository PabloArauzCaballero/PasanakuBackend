package bo.aportaya.organizador.infraestructura;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code organizador}: las filas historicas que CU-93 sanciona y reintegra (D25: ya no se crean). */
@Component
public class OrganizadorRepositorio {

    public Optional<Organizador> ver(DSLContext dsl, UUID id) {
        return dsl.select(FilasDeOrganizador.campos())
                .from(DSL.table(DSL.name("organizador", "organizador")))
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(FilasDeOrganizador::aOrganizador);
    }

    /** Con candado: lo que impide que dos evaluaciones muevan el nivel a la vez. */
    public Optional<Organizador> bloquear(DSLContext dsl, UUID id) {
        return dsl.select(FilasDeOrganizador.campos())
                .from(DSL.table(DSL.name("organizador", "organizador")))
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(FilasDeOrganizador::aOrganizador);
    }

    /** Version optimista: dos cambios que leyeron la misma version no escriben los dos. */
    public boolean cambiarEstado(DSLContext dsl, UUID id, String estadoNuevo, int versionLeida, OffsetDateTime cuando) {
        var actualizacion = dsl.update(DSL.table(DSL.name("organizador", "organizador")))
                .set(DSL.field("estado", String.class), estadoNuevo)
                .set(DSL.field("version", Integer.class), versionLeida + 1);
        if ("HABILITADO".equals(estadoNuevo)) {
            actualizacion = actualizacion.set(DSL.field("fecha_habilitacion", OffsetDateTime.class), cuando);
        }
        if ("SUSPENDIDO".equals(estadoNuevo) || "DESHABILITADO".equals(estadoNuevo)) {
            actualizacion = actualizacion.set(DSL.field("fecha_suspension", OffsetDateTime.class), cuando);
        }
        return actualizacion
                        .where(DSL.field("id", UUID.class)
                                .eq(id)
                                .and(DSL.field("version", Integer.class).eq(versionLeida)))
                        .execute()
                == 1;
    }

    public record Organizador(
            UUID id,
            UUID usuarioId,
            String estado,
            String nivel,
            int limiteGrupos,
            BigDecimal limiteMonto,
            String moneda,
            int gruposActivos,
            BigDecimal montoAdministrado,
            int version) {}
}
