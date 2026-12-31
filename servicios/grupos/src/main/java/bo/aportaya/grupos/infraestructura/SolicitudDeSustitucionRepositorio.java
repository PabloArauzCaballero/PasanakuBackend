package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.SustitucionQueEspera;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Los pedidos de cambiar al administrador. Pendiente es el que no se aplicó ni se rechazó. */
@Component
public class SolicitudDeSustitucionRepositorio {
    public Optional<PedidoDeSustitucion> porId(DSLContext dsl, UUID grupoId, UUID id) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT * FROM grupos.solicitud_sustitucion WHERE id=? AND grupo_id=?", id, grupoId))
                .map(SolicitudDeSustitucionRepositorio::pedido);
    }

    public Optional<PedidoDeSustitucion> porClave(DSLContext dsl, UUID clave) {
        return Optional.ofNullable(
                        dsl.fetchOne("SELECT * FROM grupos.solicitud_sustitucion WHERE clave_idempotencia=?", clave))
                .map(SolicitudDeSustitucionRepositorio::pedido);
    }

    /** De todos los grupos, el mas viejo primero. Si despues de pedirlo el grupo cambio de administrador, no sirve mas. */
    public List<SustitucionQueEspera> pendientes(
            DSLContext dsl, OffsetDateTime despuesDe, UUID despuesDeId, int cuantos) {
        return dsl.fetch(
                        """
                        SELECT s.*, g.nombre AS grupo_nombre, sale.usuario_id AS sale_usuario, entra.usuario_id AS entra_usuario
                          FROM grupos.solicitud_sustitucion s
                          JOIN grupos.grupo g ON g.id = s.grupo_id
                          JOIN grupos.participante sale ON sale.id = s.saliente_participante_id AND sale.es_organizador
                          JOIN grupos.participante entra ON entra.id = s.entrante_participante_id
                         WHERE s.rechazada_por IS NULL
                           AND NOT EXISTS (SELECT 1 FROM grupos.sustitucion_administrador a
                                            WHERE a.grupo_id = s.grupo_id AND a.ocurrida_en >= s.solicitada_en)
                           AND (?::timestamptz IS NULL OR (s.solicitada_en, s.id) > (?::timestamptz, ?::uuid))
                         ORDER BY s.solicitada_en, s.id
                         LIMIT ?
                        """,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        cuantos)
                .map(f -> new SustitucionQueEspera(
                        pedido(f),
                        f.get("grupo_nombre", String.class),
                        f.get("sale_usuario", UUID.class),
                        f.get("entra_usuario", UUID.class)));
    }

    /** La precondicion va en la escritura: uno ya rechazado no se vuelve a escribir. */
    public void rechazar(DSLContext dsl, UUID id, UUID quien, String motivo, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE grupos.solicitud_sustitucion
                   SET rechazada_por = ?, rechazada_en = ?::timestamptz, motivo_rechazo = ?
                 WHERE id = ? AND rechazada_por IS NULL
                """,
                quien,
                ahora,
                motivo,
                id);
    }

    public void guardar(DSLContext dsl, PedidoDeSustitucion p) {
        dsl.execute(
                """
                INSERT INTO grupos.solicitud_sustitucion
                    (id, grupo_id, saliente_participante_id, entrante_participante_id, clave_idempotencia, motivo,
                     solicitada_por, solicitada_en, correlacion_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?::timestamptz, ?)
                """,
                p.id(),
                p.grupoId(),
                p.salienteParticipanteId(),
                p.entranteParticipanteId(),
                p.clave(),
                p.motivo(),
                p.solicitadaPor(),
                p.solicitadaEn(),
                p.correlacionId());
    }

    private static PedidoDeSustitucion pedido(Record f) {
        return new PedidoDeSustitucion(
                f.get("id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("saliente_participante_id", UUID.class),
                f.get("entrante_participante_id", UUID.class),
                f.get("clave_idempotencia", UUID.class),
                f.get("motivo", String.class),
                f.get("solicitada_por", UUID.class),
                f.get("solicitada_en", OffsetDateTime.class).withOffsetSameInstant(ZoneOffset.UTC),
                f.get("correlacion_id", UUID.class),
                Optional.ofNullable(f.get("rechazada_por", UUID.class)));
    }
}
