package bo.aportaya.auditoria.infraestructura;

import bo.aportaya.auditoria.dominio.RespuestaFija;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos;
import bo.aportaya.auditoria.dominio.SolicitudDeDatos.Borrado;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code auditoria.solicitud_datos_personales}. Cada cambio lleva su condicion en la escritura: de dos personas a la vez, una sola
 * encuentra la solicitud como la leyo.
 */
@Component
public class SolicitudDatosRepositorio {

    /** Alta. Falso si ya hay una abierta de ese derecho, o si esa clave ya se uso. */
    public boolean abrir(DSLContext dsl, SolicitudDeDatos s, UUID clave) {
        return dsl.execute(
                        """
                        INSERT INTO auditoria.solicitud_datos_personales
                            (id, usuario_id, tipo, descripcion, estado, fecha_limite_legal, recibida_en, ultima_actividad,
                             clave_idempotencia)
                        VALUES (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz, ?::date, ?)
                        ON CONFLICT DO NOTHING
                        """,
                        s.id(),
                        s.titularId(),
                        s.tipo(),
                        s.descripcion(),
                        s.estado(),
                        s.limite(),
                        s.recibidaEn(),
                        s.ultimaActividad().orElse(null),
                        clave)
                == 1;
    }

    public Optional<SolicitudDeDatos> porClave(DSLContext dsl, UUID clave) {
        return dsl.fetchOptional(
                        "SELECT * FROM auditoria.solicitud_datos_personales WHERE clave_idempotencia = ?", clave)
                .map(SolicitudDatosRepositorio::mapear);
    }

    public Optional<SolicitudDeDatos> ver(DSLContext dsl, UUID id) {
        return dsl.fetchOptional("SELECT * FROM auditoria.solicitud_datos_personales WHERE id = ?", id)
                .map(SolicitudDatosRepositorio::mapear);
    }

    public List<SolicitudDeDatos> delTitular(DSLContext dsl, UUID titular, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM auditoria.solicitud_datos_personales
                         WHERE usuario_id = ? ORDER BY recibida_en DESC, id LIMIT ?
                        """,
                        titular,
                        limite)
                .map(SolicitudDatosRepositorio::mapear);
    }

    /** La cola: primero la que vence antes. */
    public List<SolicitudDeDatos> cola(
            DSLContext dsl, boolean abiertas, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(
                        """
                        SELECT * FROM auditoria.solicitud_datos_personales
                         WHERE (estado IN ('RECIBIDA', 'EN_PROCESO')) = ?
                           AND (?::timestamptz IS NULL OR (fecha_limite_legal, id) > (?::timestamptz, ?::uuid))
                         ORDER BY fecha_limite_legal, id LIMIT ?
                        """,
                        abiertas,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        limite)
                .map(SolicitudDatosRepositorio::mapear);
    }

    public boolean cerrar(
            DSLContext dsl,
            UUID id,
            RespuestaFija respuesta,
            String texto,
            Optional<String> notaInterna,
            UUID quien,
            OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE auditoria.solicitud_datos_personales
                           SET estado = ?, respuesta_fija = ?, respuesta = ?, nota_interna = ?, atendida_por = ?, atendida_en = ?::timestamptz
                         WHERE id = ? AND estado IN ('RECIBIDA', 'EN_PROCESO') AND borrado_confirmado_por IS NULL
                        """,
                        respuesta.resultado(),
                        respuesta.name(),
                        texto,
                        notaInterna.orElse(null),
                        quien,
                        ahora,
                        id)
                == 1;
    }

    public boolean proponerBorrado(
            DSLContext dsl, UUID id, LocalDate ultimaActividad, String motivo, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE auditoria.solicitud_datos_personales
                           SET estado = 'EN_PROCESO', ultima_actividad = ?::date, borrado_motivo = ?, borrado_propuesto_por = ?,
                               borrado_propuesto_en = ?::timestamptz
                         WHERE id = ? AND tipo = 'CANCELACION' AND estado IN ('RECIBIDA', 'EN_PROCESO')
                           AND borrado_propuesto_por IS NULL
                        """,
                        ultimaActividad,
                        motivo,
                        quien,
                        ahora,
                        id)
                == 1;
    }

    public boolean confirmarBorrado(DSLContext dsl, UUID id, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE auditoria.solicitud_datos_personales
                           SET borrado_confirmado_por = ?, borrado_confirmado_en = ?::timestamptz
                         WHERE id = ? AND estado = 'EN_PROCESO' AND borrado_propuesto_por IS NOT NULL
                           AND borrado_confirmado_por IS NULL
                        """,
                        quien,
                        ahora,
                        id)
                == 1;
    }

    /** La propuesta se descarta y la solicitud sigue abierta: se puede volver a proponer o rechazar el pedido. */
    public boolean descartarBorrado(DSLContext dsl, UUID id) {
        return dsl.execute(
                        """
                        UPDATE auditoria.solicitud_datos_personales
                           SET borrado_propuesto_por = NULL, borrado_propuesto_en = NULL, borrado_motivo = NULL
                         WHERE id = ? AND estado = 'EN_PROCESO' AND borrado_propuesto_por IS NOT NULL
                           AND borrado_confirmado_por IS NULL
                        """,
                        id)
                == 1;
    }

    private static SolicitudDeDatos mapear(Record f) {
        return new SolicitudDeDatos(
                f.get("id", UUID.class),
                f.get("usuario_id", UUID.class),
                f.get("tipo", String.class),
                f.get("descripcion", String.class),
                f.get("estado", String.class),
                f.get("fecha_limite_legal", OffsetDateTime.class),
                f.get("recibida_en", OffsetDateTime.class),
                Optional.ofNullable(f.get("respuesta", String.class)),
                Optional.ofNullable(f.get("nota_interna", String.class)),
                Optional.ofNullable(f.get("atendida_en", OffsetDateTime.class)),
                Optional.ofNullable(f.get("ultima_actividad", LocalDate.class)),
                Optional.ofNullable(f.get("borrado_propuesto_por", UUID.class))
                        .map(quien -> new Borrado(
                                quien,
                                f.get("borrado_propuesto_en", OffsetDateTime.class),
                                f.get("borrado_motivo", String.class),
                                Optional.ofNullable(f.get("borrado_confirmado_en", OffsetDateTime.class)))));
    }
}
