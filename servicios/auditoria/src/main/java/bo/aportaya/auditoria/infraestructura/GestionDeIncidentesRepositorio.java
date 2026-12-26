package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.EtapaDeIncidente;
import bo.aportaya.auditoria.dominio.IncidenteOperativo;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * CU-159 · Writes {@code auditoria.incidente_operativo}: the declaration (INSERT) and each stage change (UPDATE with the
 * stage the person saw as precondition, rule 96.3.2). If someone else moved it first the UPDATE matches no row and the
 * use case answers 409; there is no read-then-write window.
 */
@Component
public class GestionDeIncidentesRepositorio {

    /** What the stage check needs: the current stage and whether a root cause is already stored. */
    public record Situacion(String estado, boolean tieneCausaRaiz) {}

    /** Validated input of a declaration. */
    public record Declaracion(
            String codigo, String titulo, String severidad, String sistemaAfectado, String descripcion, int impacto) {}

    public IncidenteOperativo declarar(DSLContext dsl, Declaracion d, OffsetDateTime ahora) {
        return aIncidente(dsl.fetchOne(
                """
                insert into auditoria.incidente_operativo
                       (codigo, titulo, severidad, sistema_afectado, descripcion, impacto_usuarios, estado, detectado_en)
                values (?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
                returning id, codigo, titulo, severidad, sistema_afectado, estado, detectado_en, resuelto_en,
                          impacto_usuarios
                """,
                d.codigo(),
                d.titulo(),
                d.severidad(),
                d.sistemaAfectado(),
                d.descripcion(),
                d.impacto(),
                EtapaDeIncidente.INICIAL,
                ahora));
    }

    /** Vacio si ese hecho ya tiene un incidente sin resolver (R-AUD-17): lo decide el indice, no un SELECT previo. */
    public Optional<IncidenteOperativo> declararDetectado(
            DSLContext dsl, Declaracion d, String origenEvento, UUID origenId, OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        insert into auditoria.incidente_operativo
                               (codigo, titulo, severidad, sistema_afectado, descripcion, impacto_usuarios, estado,
                                detectado_en, origen_evento, origen_id)
                        values (?, ?, ?, ?, ?, ?, ?, ?::timestamptz, ?, ?)
                        on conflict (origen_evento, origen_id)
                              where origen_evento is not null and estado <> 'RESUELTO' do nothing
                        returning id, codigo, titulo, severidad, sistema_afectado, estado, detectado_en, resuelto_en,
                                  impacto_usuarios
                        """,
                        d.codigo(),
                        d.titulo(),
                        d.severidad(),
                        d.sistemaAfectado(),
                        d.descripcion(),
                        d.impacto(),
                        EtapaDeIncidente.INICIAL,
                        ahora,
                        origenEvento,
                        origenId)
                .map(GestionDeIncidentesRepositorio::aIncidente);
    }

    public Optional<Situacion> situacion(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        "select estado, causa_raiz is not null as tiene from auditoria.incidente_operativo where id = ?",
                        id)
                .map(r -> new Situacion(r.get("estado", String.class), r.get("tiene", Boolean.class)));
    }

    /** Moves the incident only if it is still in {@code desde}; empty when someone else moved it first. */
    public Optional<IncidenteOperativo> avanzar(
            DSLContext dsl,
            UUID id,
            String desde,
            String hacia,
            Optional<String> causaRaiz,
            Optional<String> acciones,
            OffsetDateTime ahora) {
        return dsl.fetchOptional(
                        """
                        update auditoria.incidente_operativo
                           set estado = ?,
                               causa_raiz = coalesce(?, causa_raiz),
                               acciones_correctivas = coalesce(?, acciones_correctivas),
                               resuelto_en = case when ?::boolean then ?::timestamptz else resuelto_en end
                         where id = ? and estado = ?
                        returning id, codigo, titulo, severidad, sistema_afectado, estado, detectado_en, resuelto_en,
                                  impacto_usuarios
                        """,
                        hacia,
                        causaRaiz.orElse(null),
                        acciones.orElse(null),
                        EtapaDeIncidente.RESUELTO.equals(hacia),
                        ahora,
                        id,
                        desde)
                .map(GestionDeIncidentesRepositorio::aIncidente);
    }

    private static IncidenteOperativo aIncidente(Record r) {
        return new IncidenteOperativo(
                r.get("id", UUID.class),
                r.get("codigo", String.class),
                r.get("titulo", String.class),
                r.get("severidad", String.class),
                r.get("sistema_afectado", String.class),
                r.get("estado", String.class),
                r.get("detectado_en", OffsetDateTime.class),
                Optional.ofNullable(r.get("resuelto_en", OffsetDateTime.class)),
                r.get("impacto_usuarios", Integer.class));
    }
}
