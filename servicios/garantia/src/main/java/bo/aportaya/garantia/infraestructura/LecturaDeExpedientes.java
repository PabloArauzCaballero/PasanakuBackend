package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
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

    /** Cuantos descargos esperan resolucion. */
    public long contarDescargosPendientes(DSLContext dsl) {
        return dsl.fetchCount(
                DSL.table(DSL.name("garantia", "descargo_participante")),
                DSL.field("estado", String.class).in("PRESENTADO", "EN_ANALISIS"));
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
        var dId = DSL.field(DSL.name("d", "id"), UUID.class);
        var dRegistro = DSL.field(DSL.name("d", "registro_id"), UUID.class);
        var dEstado = DSL.field(DSL.name("d", "estado"), String.class);
        var dPresentado = DSL.field(DSL.name("d", "presentado_en"), OffsetDateTime.class);
        return dsl.select(rId, rUsuario, rCodigo, rTipo, rSeveridad, rMonto, dEstado, dPresentado)
                .from(d)
                .join(r)
                .on(rId.eq(dRegistro))
                .where(dEstado.in("PRESENTADO", "EN_ANALISIS"))
                .orderBy(dPresentado.asc(), dId.asc())
                .limit(limite)
                .offset(desplazamiento)
                .fetch(f -> new DescargoPendiente(
                        f.get(rId),
                        f.get(rUsuario),
                        f.get(rCodigo),
                        f.get(rTipo),
                        f.get(rSeveridad),
                        Dinero.de(f.get(rMonto), Moneda.BOB),
                        f.get(dEstado),
                        f.get(dPresentado)));
    }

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
