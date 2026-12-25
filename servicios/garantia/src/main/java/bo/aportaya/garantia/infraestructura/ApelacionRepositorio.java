package bo.aportaya.garantia.infraestructura;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * La sancion que se contesta y su apelacion ({@code sancion}, {@code apelacion_sancion}), mas la lectura del descargo
 * que la firmeza necesita. La sancion nace cuando alguien apela un descargo rechazado: es lo que la apelacion
 * contesta, y queda {@code FIRME} o {@code REVOCADA} segun como se resuelva.
 */
@Component
public class ApelacionRepositorio {

    public record VistaDelDescargo(UUID id, String estado, UUID resueltoPor, OffsetDateTime resueltoEn) {}

    public record VistaDeLaApelacion(
            UUID id, UUID sancionId, UUID apelanteId, String estado, OffsetDateTime fechaLimiteResolucion) {}

    public Optional<VistaDelDescargo> descargoDe(DSLContext dsl, UUID registroId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("resuelto_por", UUID.class),
                        DSL.field("resuelto_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("garantia", "descargo_participante")))
                .where(DSL.field("registro_id", UUID.class).eq(registroId))
                .fetchOptional(f -> new VistaDelDescargo(
                        f.get(0, UUID.class),
                        f.get(1, String.class),
                        f.get(2, UUID.class),
                        f.get(3, OffsetDateTime.class)));
    }

    /** La apelacion mas reciente del expediente (a lo sumo una por sancion; una sancion por expediente). */
    public Optional<VistaDeLaApelacion> apelacionDe(DSLContext dsl, UUID registroId) {
        return dsl.select(
                        DSL.field(DSL.name("a", "id"), UUID.class),
                        DSL.field(DSL.name("a", "sancion_id"), UUID.class),
                        DSL.field(DSL.name("a", "apelante_id"), UUID.class),
                        DSL.field(DSL.name("a", "estado"), String.class),
                        DSL.field(DSL.name("a", "fecha_limite_resolucion"), OffsetDateTime.class))
                .from(DSL.table(DSL.name("garantia", "apelacion_sancion")).as("a"))
                .join(DSL.table(DSL.name("garantia", "sancion")).as("s"))
                .on(DSL.field(DSL.name("s", "id"), UUID.class).eq(DSL.field(DSL.name("a", "sancion_id"), UUID.class)))
                .where(DSL.field(DSL.name("s", "registro_id"), UUID.class).eq(registroId))
                .orderBy(DSL.field(DSL.name("a", "presentada_en")).desc())
                .limit(1)
                .fetchOptional(f -> new VistaDeLaApelacion(
                        f.get(0, UUID.class),
                        f.get(1, UUID.class),
                        f.get(2, UUID.class),
                        f.get(3, String.class),
                        f.get(4, OffsetDateTime.class)));
    }

    /** Se rechazo con el plazo frenado y la persona todavia no pudo enterarse: aun no rige (R-GAR-22). */
    public boolean rechazoSinEnterarse(DSLContext dsl, UUID apelacionId, UUID registroId) {
        return dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM garantia.apelacion_sancion a, garantia.fn_gar_frenos(?) f
                                        WHERE a.id = ? AND a.estado = 'RECHAZADA' AND f.hasta = 'infinity'
                                          AND f.desde <= a.resuelta_en)
                        """,
                        registroId,
                        apelacionId)
                .get(0, Boolean.class);
    }

    public UUID abrirSancion(
            DSLContext dsl,
            UUID registroId,
            UUID usuarioId,
            UUID participanteId,
            String descripcion,
            OffsetDateTime notificadaEn,
            OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "sancion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("registro_id", UUID.class), registroId)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("participante_id", UUID.class), participanteId)
                .set(DSL.field("tipo", String.class), "RESTRICCION_NUEVOS_GRUPOS")
                .set(DSL.field("descripcion", String.class), descripcion)
                .set(DSL.field("vigente_desde", OffsetDateTime.class), ahora)
                .set(DSL.field("estado", String.class), "EN_APELACION")
                .set(DSL.field("notificada_en", OffsetDateTime.class), notificadaEn)
                .execute();
        return id;
    }

    public UUID presentar(
            DSLContext dsl,
            UUID sancionId,
            UUID apelanteId,
            String argumento,
            OffsetDateTime ahora,
            OffsetDateTime fechaLimiteResolucion) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("garantia", "apelacion_sancion")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("sancion_id", UUID.class), sancionId)
                .set(DSL.field("apelante_id", UUID.class), apelanteId)
                .set(DSL.field("argumento", String.class), argumento)
                .set(DSL.field("evidencias", JSONB.class), JSONB.valueOf("[]"))
                .set(DSL.field("estado", String.class), "PRESENTADA")
                .set(DSL.field("instancia", String.class), "SOPORTE_PLATAFORMA")
                .set(DSL.field("presentada_en", OffsetDateTime.class), ahora)
                .set(DSL.field("fecha_limite_resolucion", OffsetDateTime.class), fechaLimiteResolucion)
                .execute();
        return id;
    }

    /** Solo se resuelve una vez: la condicion va en el UPDATE (regla 96.3.2). */
    public boolean resolver(
            DSLContext dsl,
            UUID apelacionId,
            boolean aceptada,
            UUID resueltaPor,
            String resolucion,
            OffsetDateTime ahora) {
        return dsl.update(DSL.table(DSL.name("garantia", "apelacion_sancion")))
                        .set(DSL.field("estado", String.class), aceptada ? "ACEPTADA" : "RECHAZADA")
                        .set(DSL.field("resuelta_por", UUID.class), resueltaPor)
                        .set(DSL.field("resolucion", String.class), resolucion)
                        .set(DSL.field("resuelta_en", OffsetDateTime.class), ahora)
                        .where(DSL.field("id", UUID.class)
                                .eq(apelacionId)
                                .and(DSL.field("estado", String.class).in("PRESENTADA", "ADMITIDA", "EN_REVISION")))
                        .execute()
                == 1;
    }

    public void cerrarSancion(DSLContext dsl, UUID sancionId, boolean firme, OffsetDateTime ahora) {
        dsl.update(DSL.table(DSL.name("garantia", "sancion")))
                .set(DSL.field("estado", String.class), firme ? "FIRME" : "REVOCADA")
                .set(DSL.field("firme_en", OffsetDateTime.class), firme ? ahora : null)
                .where(DSL.field("id", UUID.class).eq(sancionId))
                .execute();
    }
}
