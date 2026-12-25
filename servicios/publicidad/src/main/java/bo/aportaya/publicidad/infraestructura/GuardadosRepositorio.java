package bo.aportaya.publicidad.infraestructura;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@code publicacion_guardada} (CU-162, R-PUB-19). La politica de fila ya limita a la persona; el filtro lo repite. */
@Component
public class GuardadosRepositorio {

    public void guardar(DSLContext dsl, UUID persona, UUID publicacionId, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO publicidad.publicacion_guardada (id, usuario_id, publicacion_comercial_id, guardada_en)
                VALUES (gen_random_uuid(), ?::uuid, ?::uuid, ?::timestamptz)
                ON CONFLICT (usuario_id, publicacion_comercial_id)
                    DO UPDATE SET guardada_en = excluded.guardada_en, quitada_en = NULL
                    WHERE publicacion_guardada.quitada_en IS NOT NULL
                """,
                persona,
                publicacionId,
                ahora);
    }

    /** Baja logica: ningun servicio tiene DELETE sobre sus tablas. */
    public void quitar(DSLContext dsl, UUID persona, UUID publicacionId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.publicacion_guardada SET quitada_en = ?::timestamptz
                 WHERE usuario_id = ?::uuid AND publicacion_comercial_id = ?::uuid AND quitada_en IS NULL
                """,
                ahora,
                persona,
                publicacionId);
    }

    public int cuantos(DSLContext dsl, UUID persona) {
        return dsl.fetchOne(
                        "SELECT count(*) FROM publicidad.publicacion_guardada WHERE usuario_id = ?::uuid AND quitada_en IS NULL",
                        persona)
                .get(0, Integer.class);
    }

    /** De esas publicaciones, cuales guardo la persona. */
    public Set<UUID> cuales(DSLContext dsl, UUID persona, Collection<UUID> publicaciones) {
        if (publicaciones.isEmpty()) {
            return Set.of();
        }
        return dsl
                .fetch(
                        """
                        SELECT publicacion_comercial_id FROM publicidad.publicacion_guardada
                         WHERE usuario_id = ?::uuid AND quitada_en IS NULL
                           AND publicacion_comercial_id = ANY (?::uuid[])
                        """,
                        persona,
                        publicaciones.toArray(UUID[]::new))
                .stream()
                .map(f -> f.get(0, UUID.class))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * De lo ultimo a lo primero, desempate por id. Lo que moderacion retiro (pieza sin aprobar) no sale: mostrarlo seria
     * publicar algo que nadie reviso.
     */
    public List<Guardado> pagina(
            DSLContext dsl, UUID persona, Optional<OffsetDateTime> antesDe, Optional<UUID> antesDeId, int n) {
        OffsetDateTime fecha = antesDe.orElse(null);
        return dsl.fetch(
                        """
                        SELECT g.id, g.publicacion_comercial_id, g.guardada_en
                          FROM publicidad.publicacion_guardada g
                          JOIN publicidad.publicacion_comercial p ON p.id = g.publicacion_comercial_id
                          JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
                         WHERE g.usuario_id = ?::uuid AND g.quitada_en IS NULL
                           AND (?::timestamptz IS NULL OR (g.guardada_en, g.id) < (?::timestamptz, ?::uuid))
                         ORDER BY g.guardada_en DESC, g.id DESC LIMIT ?
                        """,
                        persona,
                        fecha,
                        fecha,
                        antesDeId.orElse(null),
                        n)
                .map(f -> new Guardado(
                        f.get("id", UUID.class),
                        f.get("publicacion_comercial_id", UUID.class),
                        f.get("guardada_en", OffsetDateTime.class)));
    }

    public record Guardado(UUID id, UUID publicacionId, OffsetDateTime guardadaEn) {}
}
