package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.SelectFieldOrAsterisk;
import org.jooq.SelectOnConditionStep;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Las lecturas de P-12 sobre lo que ya persiste el modelo ({@code descargo_participante},
 * {@code evidencia_incumplimiento}, {@code registro_incumplimiento}). Aparte de {@link ExpedienteRepositorio}, que
 * escribe el expediente: aca solo se lee, y nada de lo que se lee identifica a quien presento ni a quien resolvio.
 */
@Component
public class LecturaDeExpedientes {

    /** El descargo del expediente completo (lectura de P-12). No trae quien lo presento ni quien lo resolvio. */
    public Optional<VistaDescargo> descargoCompleto(DSLContext dsl, UUID registroId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("estado", String.class),
                        DSL.field("argumento", String.class),
                        DSL.field("evidencias", JSONB.class),
                        DSL.field("presentado_en", OffsetDateTime.class),
                        DSL.field("resolucion", String.class),
                        DSL.field("resuelto_en", OffsetDateTime.class))
                .from(DSL.table(DSL.name("garantia", "descargo_participante")))
                .where(DSL.field("registro_id", UUID.class).eq(registroId))
                .fetchOptional(f -> new VistaDescargo(
                        f.get("id", UUID.class),
                        f.get("estado", String.class),
                        f.get("argumento", String.class),
                        f.get("evidencias", JSONB.class).data(),
                        f.get("presentado_en", OffsetDateTime.class),
                        f.get("resolucion", String.class),
                        f.get("resuelto_en", OffsetDateTime.class)));
    }

    /** La evidencia del expediente, por referencia: nunca el contenido estructurado ni quien la aporto. */
    public List<VistaEvidencia> evidenciasDe(DSLContext dsl, UUID registroId) {
        return dsl.select(
                        DSL.field("id", UUID.class),
                        DSL.field("tipo", String.class),
                        DSL.field("descripcion", String.class),
                        DSL.field("url_archivo", String.class),
                        DSL.field("hash_archivo", String.class),
                        DSL.field("fecha_hora", OffsetDateTime.class))
                .from(DSL.table(DSL.name("garantia", "evidencia_incumplimiento")))
                .where(DSL.field("registro_id", UUID.class).eq(registroId))
                .orderBy(DSL.field("fecha_hora").asc(), DSL.field("id").asc())
                .fetch(f -> new VistaEvidencia(
                        f.get("id", UUID.class),
                        f.get("tipo", String.class),
                        f.get("descripcion", String.class),
                        f.get("url_archivo", String.class),
                        f.get("hash_archivo", String.class),
                        f.get("fecha_hora", OffsetDateTime.class)));
    }

    /** Un expediente anulado ya no espera respuesta de nadie. */
    private static Condition sinAnular(String registroId) {
        return DSL.condition(
                "NOT EXISTS (SELECT 1 FROM garantia.historial_estado_incumplimiento h WHERE h.registro_id = "
                        + registroId + " AND h.estado_nuevo = 'ANULADO_POR_ERROR')");
    }

    /** Cuantos descargos esperan resolucion. */
    public long contarDescargosPendientes(DSLContext dsl) {
        return dsl.fetchCount(
                DSL.table(DSL.name("garantia", "descargo_participante")),
                DSL.field("estado", String.class)
                        .in("PRESENTADO", "EN_ANALISIS")
                        .and(sinAnular("descargo_participante.registro_id")));
    }

    /** La cola de P-12, del mas antiguo al mas reciente, con desempate estable por id. */
    public List<DescargoPendiente> descargosPendientes(DSLContext dsl, int limite, int desplazamiento) {
        var d = DSL.table(DSL.name("garantia", "descargo_participante")).as("d");
        var r = DSL.table(DSL.name("garantia", "registro_incumplimiento")).as("r");
        var rId = DSL.field(DSL.name("r", "id"), UUID.class);
        var rUsuario = DSL.field(DSL.name("r", "usuario_id"), UUID.class);
        var rCodigo = DSL.field(DSL.name("r", "codigo_expediente"), String.class);
        var rTipo = DSL.field(DSL.name("r", "tipo"), String.class);
        var rSeveridad = DSL.field(DSL.name("r", "severidad"), String.class);
        var rMonto = DSL.field(DSL.name("r", "monto_involucrado"), BigDecimal.class);
        var rMoneda = DSL.field(DSL.name("r", "moneda"), String.class);
        var dId = DSL.field(DSL.name("d", "id"), UUID.class);
        var dRegistro = DSL.field(DSL.name("d", "registro_id"), UUID.class);
        var dEstado = DSL.field(DSL.name("d", "estado"), String.class);
        var dPresentado = DSL.field(DSL.name("d", "presentado_en"), OffsetDateTime.class);
        return dsl.select(rId, rUsuario, rCodigo, rTipo, rSeveridad, rMonto, rMoneda, dEstado, dPresentado)
                .from(d)
                .join(r)
                .on(rId.eq(dRegistro))
                .where(dEstado.in("PRESENTADO", "EN_ANALISIS").and(sinAnular("d.registro_id")))
                .orderBy(dPresentado.asc(), dId.asc())
                .limit(limite)
                .offset(desplazamiento)
                .fetch(f -> new DescargoPendiente(
                        f.get(rId),
                        f.get(rUsuario),
                        f.get(rCodigo),
                        f.get(rTipo),
                        f.get(rSeveridad),
                        ImporteInvolucrado.de(f),
                        f.get(dEstado),
                        f.get(dPresentado)));
    }

    private static final Condition SIN_RESOLVER = de("a", "estado", String.class)
            .in("PRESENTADA", "ADMITIDA", "EN_REVISION")
            .and(sinAnular("r.id"));
    private static final Field<OffsetDateTime> PRESENTADA_EN = de("a", "presentada_en", OffsetDateTime.class);
    private static final Field<UUID> APELACION_ID = de("a", "id", UUID.class);

    /** Las apelaciones sin resolver, de la mas antigua a la mas reciente, con desempate estable por id. */
    public List<Apelacion> apelacionesPendientes(DSLContext dsl, int limite, int desplazamiento) {
        return apelaciones(dsl)
                .where(SIN_RESOLVER)
                .orderBy(PRESENTADA_EN.asc(), APELACION_ID.asc())
                .limit(limite)
                .offset(desplazamiento)
                .fetch(LecturaDeExpedientes::apelacion);
    }

    public long contarApelacionesPendientes(DSLContext dsl) {
        return dsl.fetchCount(apelaciones(dsl).where(SIN_RESOLVER));
    }

    /** La apelacion del expediente: a lo sumo una por sancion y una sancion por expediente; si no, la mas reciente. */
    public Optional<Apelacion> apelacionDe(DSLContext dsl, UUID expedienteId) {
        return apelaciones(dsl)
                .where(de("r", "id", UUID.class).eq(expedienteId))
                .orderBy(PRESENTADA_EN.desc(), APELACION_ID.asc())
                .limit(1)
                .fetchOptional(LecturaDeExpedientes::apelacion);
    }

    private static SelectOnConditionStep<Record> apelaciones(DSLContext dsl) {
        return dsl.select(List.<SelectFieldOrAsterisk>of(
                        de("r", "id", UUID.class),
                        de("r", "usuario_id", UUID.class),
                        de("r", "codigo_expediente", String.class),
                        de("r", "tipo", String.class),
                        de("r", "severidad", String.class),
                        de("r", "monto_involucrado", BigDecimal.class),
                        de("r", "moneda", String.class),
                        de("d", "resuelto_por", UUID.class),
                        de("a", "estado", String.class),
                        de("a", "argumento", String.class),
                        PRESENTADA_EN,
                        de("a", "fecha_limite_resolucion", OffsetDateTime.class),
                        de("a", "resolucion", String.class),
                        de("a", "resuelta_en", OffsetDateTime.class)))
                .from(tabla("apelacion_sancion").as("a"))
                .join(tabla("sancion").as("s"))
                .on(de("s", "id", UUID.class).eq(de("a", "sancion_id", UUID.class)))
                .join(tabla("registro_incumplimiento").as("r"))
                .on(de("r", "id", UUID.class).eq(de("s", "registro_id", UUID.class)))
                .leftJoin(tabla("descargo_participante").as("d"))
                .on(de("d", "registro_id", UUID.class).eq(de("r", "id", UUID.class)));
    }

    private static Table<Record> tabla(String nombre) {
        return DSL.table(DSL.name("garantia", nombre));
    }

    private static <T> Field<T> de(String alias, String columna, Class<T> tipo) {
        return DSL.field(DSL.name(alias, columna), tipo);
    }

    private static Apelacion apelacion(Record f) {
        return new Apelacion(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("codigo_expediente", String.class),
                f.get("tipo", String.class),
                f.get("severidad", String.class),
                ImporteInvolucrado.de(f),
                f.get("resuelto_por", UUID.class),
                f.get("estado", String.class),
                f.get("argumento", String.class),
                f.get("presentada_en", OffsetDateTime.class),
                f.get("fecha_limite_resolucion", OffsetDateTime.class),
                f.get("resolucion", String.class),
                f.get("resuelta_en", OffsetDateTime.class));
    }

    /** {@code usuarioId} y {@code descargoResueltoPor} no salen del servicio: dicen si quien pregunta puede resolver. */
    public record Apelacion(
            UUID expedienteId,
            UUID usuarioId,
            String codigoExpediente,
            String tipo,
            String severidad,
            Dinero montoInvolucrado,
            UUID descargoResueltoPor,
            String estado,
            String argumento,
            OffsetDateTime presentadaEn,
            OffsetDateTime resolverAntesDe,
            String resolucion,
            OffsetDateTime resueltaEn) {}

    public record VistaDescargo(
            UUID id,
            String estado,
            String argumento,
            String evidenciasJson,
            OffsetDateTime presentadoEn,
            String resolucion,
            OffsetDateTime resueltoEn) {}

    public record VistaEvidencia(
            UUID id,
            String tipo,
            String descripcion,
            String urlArchivo,
            String hashArchivo,
            OffsetDateTime fechaHora) {}

    public record DescargoPendiente(
            UUID expedienteId,
            UUID usuarioId,
            String codigoExpediente,
            String tipo,
            String severidad,
            Dinero montoInvolucrado,
            String estadoDelDescargo,
            OffsetDateTime presentadoEn) {}
}
