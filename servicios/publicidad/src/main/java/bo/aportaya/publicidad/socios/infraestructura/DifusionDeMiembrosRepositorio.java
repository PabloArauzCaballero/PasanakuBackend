package bo.aportaya.publicidad.socios.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los vinculos cuyo ultimo cambio todavia no se aviso (R-PUB-22). */
@Component
public class DifusionDeMiembrosRepositorio {

    /** Toma los pendientes; los que ya tomo otra corrida se saltean. */
    public List<Miembro> tomar(DSLContext dsl, int tope) {
        return dsl.fetch(
                        """
                        SELECT id, socio_comercial_id, usuario_id, rol, estado, coalesce(version, 0) AS version
                          FROM publicidad.representante_socio_comercial
                         WHERE rol IS NOT NULL AND (version_difundida IS NULL OR version_difundida < coalesce(version, 0))
                         ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED
                        """,
                        tope)
                .map(f -> new Miembro(
                        f.get("id", UUID.class),
                        f.get("socio_comercial_id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("rol", String.class),
                        "ACTIVO".equals(f.get("estado", String.class)),
                        f.get("version", Long.class)));
    }

    public void marcar(DSLContext dsl, Miembro m) {
        dsl.execute(
                "UPDATE publicidad.representante_socio_comercial SET version_difundida = ? WHERE id = ?::uuid",
                m.version(),
                m.id());
    }

    public record Miembro(UUID id, UUID socioId, UUID usuarioId, String rol, boolean activo, long version) {}
}
