package bo.aportaya.transparencia.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Los grupos que cerraron su ciclo y esperan que se cierre un expediente para saber si les corresponde el logro. */
@Repository
public class LogroPendienteRepositorio {

    public record Pendiente(UUID id, UUID grupoId, int ciclo, UUID correlationId) {}

    /** Una fila por grupo, ciclo y logro: la decide el indice unico, asi un segundo aviso del mismo ciclo no repite. */
    public boolean anotar(
            DSLContext dsl, UUID grupoId, int ciclo, String codigo, UUID correlationId, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO transparencia.logro_pendiente
                            (grupo_id, ciclo, codigo, estado, correlation_id, pendiente_desde)
                        VALUES (?, ?, ?, 'PENDIENTE', ?, ?::timestamptz)
                        ON CONFLICT (ciclo, codigo, grupo_id) DO NOTHING
                        """,
                        grupoId,
                        (short) ciclo,
                        codigo,
                        correlationId,
                        ahora)
                == 1;
    }

    /** Las que esperan, primero las que hace mas que no se miran: si no entran todas en una vuelta, siguen en la otra. */
    public List<Pendiente> porRevisar(DSLContext dsl, String codigo, int limite) {
        return dsl.fetch(
                        """
                        SELECT id, grupo_id, ciclo, correlation_id FROM transparencia.logro_pendiente
                         WHERE estado = 'PENDIENTE' AND codigo = ?
                         ORDER BY revisado_en NULLS FIRST, pendiente_desde, id
                         LIMIT ?
                        """,
                        codigo,
                        limite)
                .map(f -> new Pendiente(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        f.get("ciclo", Integer.class),
                        f.get("correlation_id", UUID.class)));
    }

    public void revisada(DSLContext dsl, UUID id, OffsetDateTime ahora) {
        dsl.execute(
                "UPDATE transparencia.logro_pendiente SET revisado_en = ?::timestamptz WHERE id = ? AND estado = 'PENDIENTE'",
                ahora,
                id);
    }

    public boolean resolver(DSLContext dsl, UUID id, String estado, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE transparencia.logro_pendiente
                           SET estado = ?, revisado_en = ?::timestamptz, resuelto_en = ?::timestamptz
                         WHERE id = ? AND estado = 'PENDIENTE'
                        """,
                        estado,
                        ahora,
                        ahora,
                        id)
                == 1;
    }

    /** Desde cuando espera la mas vieja; vacio si no espera ninguna. */
    public Optional<OffsetDateTime> masVieja(DSLContext dsl) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT min(pendiente_desde) FROM transparencia.logro_pendiente WHERE estado = 'PENDIENTE'")
                .get(0, OffsetDateTime.class));
    }
}
