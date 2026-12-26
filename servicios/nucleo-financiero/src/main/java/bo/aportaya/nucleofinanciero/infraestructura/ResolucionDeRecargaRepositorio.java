package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.ResolucionDeRecarga;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code nucleo_financiero.resolucion_recarga_sin_acreditar} (R-BIL-42): quien propone y quien aprueba son dos personas. */
@Component
public class ResolucionDeRecargaRepositorio {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADA = "APROBADA";
    public static final String RECHAZADA = "RECHAZADA";

    private static final org.jooq.Table<Record> TABLA =
            DSL.table(DSL.name("nucleo_financiero", "resolucion_recarga_sin_acreditar"));

    /** Vacio si ya habia una propuesta viva, o esa clave ya se uso: decide el indice, no una consulta previa. */
    public Optional<UUID> proponer(
            DSLContext dsl, UUID recargaId, String accion, String motivo, UUID por, UUID clave, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        int escritas = dsl.insertInto(TABLA)
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("recarga_sin_acreditar_id", UUID.class), recargaId)
                .set(DSL.field("accion", String.class), accion)
                .set(DSL.field("motivo", String.class), motivo)
                .set(DSL.field("estado", String.class), PENDIENTE)
                .set(DSL.field("propuesta_por", UUID.class), por)
                .set(DSL.field("propuesta_en", OffsetDateTime.class), ahora)
                .set(DSL.field("clave_idempotencia", UUID.class), clave)
                .onConflictDoNothing()
                .execute();
        return escritas == 1 ? Optional.of(id) : Optional.empty();
    }

    public Optional<ResolucionDeRecarga> porClave(DSLContext dsl, UUID clave) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("clave_idempotencia", UUID.class).eq(clave))
                .fetchOptional(ResolucionDeRecargaRepositorio::leer);
    }

    public Optional<ResolucionDeRecarga> ver(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(ResolucionDeRecargaRepositorio::leer);
    }

    public Optional<ResolucionDeRecarga> bloquear(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(ResolucionDeRecargaRepositorio::leer);
    }

    /** La propuesta que espera revision de cada una de esas recargas. */
    public List<ResolucionDeRecarga> vivas(DSLContext dsl, Collection<UUID> recargas) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("recarga_sin_acreditar_id", UUID.class).in(recargas))
                .and(DSL.field("estado", String.class).eq(PENDIENTE))
                .fetch(ResolucionDeRecargaRepositorio::leer);
    }

    public boolean revisar(
            DSLContext dsl, UUID id, String estado, UUID por, String motivoRechazo, OffsetDateTime ahora) {
        return dsl.update(TABLA)
                        .set(DSL.field("estado", String.class), estado)
                        .set(DSL.field("revisada_por", UUID.class), por)
                        .set(DSL.field("revisada_en", OffsetDateTime.class), ahora)
                        .set(DSL.field("motivo_rechazo", String.class), motivoRechazo)
                        .where(DSL.field("id", UUID.class).eq(id))
                        .and(DSL.field("estado", String.class).eq(PENDIENTE))
                        .execute()
                == 1;
    }

    private static ResolucionDeRecarga leer(Record f) {
        return new ResolucionDeRecarga(
                f.get("id", UUID.class),
                f.get("recarga_sin_acreditar_id", UUID.class),
                f.get("accion", String.class),
                f.get("motivo", String.class),
                f.get("estado", String.class),
                f.get("propuesta_por", UUID.class),
                f.get("propuesta_en", OffsetDateTime.class));
    }
}
