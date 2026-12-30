package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.plataforma.dominio.TextoSinDatosPersonales;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * Acceso a {@code comun.bitacora_evento}, la bitacora inmutable encadenada por hash.
 */
@Component
public class BitacoraRepositorio {

    public record RegistroEvento(
            UUID id,
            Long secuencia,
            String entidad,
            UUID entidadId,
            String accion,
            UUID actorUsuarioId,
            String actorRol,
            String origen,
            String ipOrigen,
            String agenteUsuario,
            UUID correlationId,
            String valorAnteriorJson,
            String valorNuevoJson,
            String camposModificados,
            String motivo,
            String hashRegistro,
            String hashAnterior,
            OffsetDateTime fechaHora) {}

    public void registrarCambioDeConfiguracion(
            DSLContext dsl,
            String entidad,
            UUID entidadId,
            UUID actorUsuarioId,
            String actorRol,
            UUID correlationId,
            String valorAnteriorJson,
            String valorNuevoJson,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), entidad)
                .set(DSL.field("entidad_id", UUID.class), entidadId)
                .set(DSL.field("accion", String.class), "CAMBIO_CONFIGURACION")
                .set(DSL.field("actor_usuario_id", UUID.class), actorUsuarioId)
                .set(DSL.field("actor_rol", String.class), actorRol)
                .set(DSL.field("origen", String.class), "PANEL_ADMIN")
                .set(DSL.field("correlation_id", UUID.class), correlationId)
                .set(
                        DSL.field("valor_anterior", JSONB.class),
                        valorAnteriorJson == null ? null : JSONB.valueOf(valorAnteriorJson))
                .set(DSL.field("valor_nuevo", JSONB.class), JSONB.valueOf(valorNuevoJson))
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }

    public void registrarCambioDeCatalogo(
            DSLContext dsl,
            String entidad,
            UUID entidadId,
            String accion,
            UUID actorUsuarioId,
            String actorRol,
            UUID correlationId,
            String valorAnteriorJson,
            String valorNuevoJson,
            String motivo,
            OffsetDateTime ahora) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), entidad)
                .set(DSL.field("entidad_id", UUID.class), entidadId)
                .set(DSL.field("accion", String.class), accion)
                .set(DSL.field("actor_usuario_id", UUID.class), actorUsuarioId)
                .set(DSL.field("actor_rol", String.class), actorRol)
                .set(DSL.field("origen", String.class), "PANEL_ADMIN")
                .set(DSL.field("correlation_id", UUID.class), correlationId)
                .set(
                        DSL.field("valor_anterior", JSONB.class),
                        valorAnteriorJson == null ? null : JSONB.valueOf(valorAnteriorJson))
                .set(DSL.field("valor_nuevo", JSONB.class), JSONB.valueOf(valorNuevoJson))
                .set(DSL.field("motivo", String.class), TextoSinDatosPersonales.de(motivo))
                .set(DSL.field("fecha_hora", OffsetDateTime.class), ahora)
                .execute();
    }

    /** GU-07 · un cambio de acceso publicado por identidad. El hash de la cadena lo calcula la base. */
    public record CambioDeAcceso(
            String entidad,
            UUID entidadId,
            String accion,
            UUID actorUsuarioId,
            String actorRol,
            String origen,
            UUID correlationId,
            String valorNuevoJson,
            String motivo,
            OffsetDateTime ocurridoEn) {}

    public void registrarCambioDeAcceso(DSLContext dsl, CambioDeAcceso cambio) {
        dsl.insertInto(DSL.table(DSL.name("comun", "bitacora_evento")))
                .set(DSL.field("id", UUID.class), UUID.randomUUID())
                .set(DSL.field("entidad", String.class), cambio.entidad())
                .set(DSL.field("entidad_id", UUID.class), cambio.entidadId())
                .set(DSL.field("accion", String.class), cambio.accion())
                .set(DSL.field("actor_usuario_id", UUID.class), cambio.actorUsuarioId())
                .set(DSL.field("actor_rol", String.class), cambio.actorRol())
                .set(DSL.field("origen", String.class), cambio.origen())
                .set(DSL.field("correlation_id", UUID.class), cambio.correlationId())
                .set(DSL.field("valor_nuevo", JSONB.class), JSONB.valueOf(cambio.valorNuevoJson()))
                .set(DSL.field("motivo", String.class), cambio.motivo())
                .set(DSL.field("fecha_hora", OffsetDateTime.class), cambio.ocurridoEn())
                .execute();
    }

    /**
     * {@code veReservado}: lo que pide otro permiso queda fuera en la misma consulta, asi que ni el tamano de la pagina ni
     * los filtros lo delatan. Las filas de antes de la marca no se pueden corregir (append-only): se reconocen por lo que
     * escribian los dos servicios que anotan algo reservado.
     */
    public List<RegistroEvento> listar(
            DSLContext dsl,
            String entidad,
            String accion,
            UUID actorUsuarioId,
            OffsetDateTime desde,
            OffsetDateTime hasta,
            OffsetDateTime antesDe,
            UUID antesDeId,
            int limite,
            boolean veReservado) {
        return dsl.fetch(
                        """
                SELECT id, secuencia, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen,
                       ip_origen::varchar AS ip_origen, agente_usuario, correlation_id,
                       valor_anterior::text AS valor_anterior, valor_nuevo::text AS valor_nuevo,
                       campos_modificados, motivo, hash_registro, hash_anterior, fecha_hora
                  FROM comun.bitacora_evento
                 WHERE (?::varchar IS NULL OR entidad = ?::varchar)
                   AND (?::varchar IS NULL OR accion = ?::varchar)
                   AND (?::uuid IS NULL
                        OR (actor_usuario_id = ?::uuid AND entidad NOT IN ('cribado_contraparte', 'freno_de_salidas', 'control_de_personas')))
                   AND (?::timestamptz IS NULL OR fecha_hora >= ?::timestamptz)
                   AND (?::timestamptz IS NULL OR fecha_hora <= ?::timestamptz)
                   AND (?::timestamptz IS NULL OR (fecha_hora, id) < (?::timestamptz, ?::uuid))
                   AND (?::boolean
                        OR NOT (reservada
                                OR entidad IN ('cribado_contraparte', 'freno_de_salidas', 'control_de_personas',
                                           'requerimiento_autoridad', 'evaluacion_de_limites')
                                OR coalesce(motivo, '') = 'Cumplimiento elevo la debida diligencia'))
                 ORDER BY fecha_hora DESC, id DESC
                 LIMIT ?
                """,
                        entidad,
                        entidad,
                        accion,
                        accion,
                        actorUsuarioId,
                        actorUsuarioId,
                        desde,
                        desde,
                        hasta,
                        hasta,
                        antesDe,
                        antesDe,
                        antesDeId,
                        veReservado,
                        limite)
                .map(this::mapearRegistro);
    }

    public Optional<RegistroEvento> buscarPorId(DSLContext dsl, UUID id, boolean veReservado) {
        return dsl.fetchOptional(
                        """
                SELECT id, secuencia, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen,
                       ip_origen::varchar AS ip_origen, agente_usuario, correlation_id,
                       valor_anterior::text AS valor_anterior, valor_nuevo::text AS valor_nuevo,
                       campos_modificados, motivo, hash_registro, hash_anterior, fecha_hora
                  FROM comun.bitacora_evento
                 WHERE id = ?
                   AND (?::boolean
                        OR NOT (reservada
                                OR entidad IN ('cribado_contraparte', 'freno_de_salidas', 'control_de_personas',
                                           'requerimiento_autoridad', 'evaluacion_de_limites')
                                OR coalesce(motivo, '') = 'Cumplimiento elevo la debida diligencia'))
                 LIMIT 1
                """,
                        id,
                        veReservado)
                .map(this::mapearRegistro);
    }

    /**
     * Los controles de Cumplimiento sobre personas salen de aca sin quien, sobre que ni por que, para TODOS: el detalle se ve
     * solo en cumplimiento, que sabe a quien no mostrarselo. Queda la fila, para que la cadena se vea entera. Tampoco se
     * encuentran filtrando por actor: seria decirlo.
     */
    private static final Set<String> RESERVADAS =
            Set.of("cribado_contraparte", "freno_de_salidas", "control_de_personas");

    private static final UUID SIN_DETALLE = new UUID(0, 0);

    private RegistroEvento mapearRegistro(Record r) {
        if (RESERVADAS.contains(r.get("entidad", String.class))) {
            return new RegistroEvento(
                    r.get("id", UUID.class),
                    r.get("secuencia", Long.class),
                    r.get("entidad", String.class),
                    SIN_DETALLE,
                    r.get("accion", String.class),
                    null,
                    null,
                    r.get("origen", String.class),
                    null,
                    null,
                    SIN_DETALLE,
                    null,
                    null,
                    null,
                    null,
                    r.get("hash_registro", String.class),
                    r.get("hash_anterior", String.class),
                    r.get("fecha_hora", OffsetDateTime.class));
        }
        return new RegistroEvento(
                r.get("id", UUID.class),
                r.get("secuencia", Long.class),
                r.get("entidad", String.class),
                r.get("entidad_id", UUID.class),
                r.get("accion", String.class),
                r.get("actor_usuario_id", UUID.class),
                r.get("actor_rol", String.class),
                r.get("origen", String.class),
                r.get("ip_origen", String.class),
                r.get("agente_usuario", String.class),
                r.get("correlation_id", UUID.class),
                r.get("valor_anterior", String.class),
                r.get("valor_nuevo", String.class),
                r.get("campos_modificados", String.class),
                r.get("motivo", String.class),
                r.get("hash_registro", String.class),
                r.get("hash_anterior", String.class),
                r.get("fecha_hora", OffsetDateTime.class));
    }
}
