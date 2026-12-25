package bo.aportaya.aportes.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** {@code aportes.resolucion_pago_sin_aplicar} (R-BIL-41): quien propone y quien aprueba son dos personas. */
@Component
public class ResolucionDePagoRepositorio {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APROBADA = "APROBADA";
    public static final String RECHAZADA = "RECHAZADA";

    private static final org.jooq.Table<Record> TABLA = DSL.table(DSL.name("aportes", "resolucion_pago_sin_aplicar"));

    public record Resolucion(
            UUID id,
            UUID pagoSinAplicarId,
            String accion,
            String motivo,
            String estado,
            UUID propuestaPor,
            OffsetDateTime propuestaEn) {}

    /** Vacio si ya habia una propuesta viva, o esa clave ya se uso: decide el indice, no una consulta previa. */
    public Optional<UUID> proponer(
            DSLContext dsl, UUID pagoId, String accion, String motivo, UUID por, UUID clave, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        int escritas = dsl.insertInto(TABLA)
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("pago_sin_aplicar_id", UUID.class), pagoId)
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

    public Optional<Resolucion> porClave(DSLContext dsl, UUID clave) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("clave_idempotencia", UUID.class).eq(clave))
                .fetchOptional(ResolucionDePagoRepositorio::leer);
    }

    public Optional<Resolucion> ver(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .fetchOptional(ResolucionDePagoRepositorio::leer);
    }

    public Optional<Resolucion> bloquear(DSLContext dsl, UUID id) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("id", UUID.class).eq(id))
                .forUpdate()
                .fetchOptional(ResolucionDePagoRepositorio::leer);
    }

    /** La propuesta que espera revision de cada uno de esos pagos. */
    public List<Resolucion> vivas(DSLContext dsl, Collection<UUID> pagos) {
        return dsl.selectFrom(TABLA)
                .where(DSL.field("pago_sin_aplicar_id", UUID.class).in(pagos))
                .and(DSL.field("estado", String.class).eq(PENDIENTE))
                .fetch(ResolucionDePagoRepositorio::leer);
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

    private static Resolucion leer(Record f) {
        return new Resolucion(
                f.get("id", UUID.class),
                f.get("pago_sin_aplicar_id", UUID.class),
                f.get("accion", String.class),
                f.get("motivo", String.class),
                f.get("estado", String.class),
                f.get("propuesta_por", UUID.class),
                f.get("propuesta_en", OffsetDateTime.class));
    }
}
