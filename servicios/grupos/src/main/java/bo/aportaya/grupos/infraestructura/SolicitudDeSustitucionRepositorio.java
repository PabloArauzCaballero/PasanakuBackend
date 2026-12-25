package bo.aportaya.grupos.infraestructura;

import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Los pedidos de cambiar al administrador. La tabla es append-only: pendiente es el que todavía no se aplicó. */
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

    /** Sin aplicar, y con el mismo administrador que cuando se pidió: si ya es otro, ese pedido no sirve más. */
    public List<PedidoDeSustitucion> pendientes(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(
                        """
                        SELECT s.* FROM grupos.solicitud_sustitucion s
                          JOIN grupos.participante p ON p.id = s.saliente_participante_id AND p.es_organizador
                         WHERE s.grupo_id = ?
                           AND NOT EXISTS (SELECT 1 FROM grupos.sustitucion_administrador a
                                            WHERE a.clave_idempotencia = s.id)
                         ORDER BY s.solicitada_en DESC, s.id
                         LIMIT 50
                        """,
                        grupoId)
                .map(SolicitudDeSustitucionRepositorio::pedido);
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
                f.get("correlacion_id", UUID.class));
    }
}
