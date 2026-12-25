package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.FotoDelProducto;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * {@code publicacion_imagen} con su pieza (CU-147, R-PUB-18). Toda escritura toma antes el candado de la publicacion
 * ({@link #bloquear}): dos altas simultaneas no eligen el mismo lugar, y la base igual lo impide.
 */
@Component
public class FotosDelProductoRepositorio {

    /** La portada primero (lugar 0) y despues las adicionales. La foto de portada se nombra con el id de su pieza. */
    public List<FotoDelProducto> delProducto(DSLContext dsl, UUID socioId, UUID publicacionId) {
        return dsl.fetch(
                        """
                        SELECT f.id, f.portada, f.texto_alternativo, c.url_recurso, c.estado_moderacion,
                               (SELECT r.motivo FROM publicidad.revision_creativa r WHERE r.pieza_creativa_id = c.id
                                 AND c.estado_moderacion = 'RECHAZADA' ORDER BY r.revisada_en DESC, r.id DESC LIMIT 1) AS motivo
                          FROM (SELECT p.pieza_creativa_id AS id, p.pieza_creativa_id AS pieza, TRUE AS portada,
                                       NULL::varchar AS texto_alternativo, 0 AS orden
                                  FROM publicidad.publicacion_comercial p
                                 WHERE p.id = ?::uuid AND p.socio_comercial_id = ?::uuid
                                UNION ALL
                                SELECT i.id, i.pieza_creativa_id, FALSE, i.texto_alternativo, i.orden
                                  FROM publicidad.publicacion_imagen i
                                  JOIN publicidad.publicacion_comercial p ON p.id = i.publicacion_comercial_id
                                 WHERE p.id = ?::uuid AND p.socio_comercial_id = ?::uuid AND i.quitada_en IS NULL) f
                          JOIN publicidad.pieza_creativa c ON c.id = f.pieza
                         ORDER BY f.orden, f.id
                        """,
                        publicacionId,
                        socioId,
                        publicacionId,
                        socioId)
                .map(r -> new FotoDelProducto(
                        r.get("id", UUID.class),
                        r.get("portada", Boolean.class),
                        r.get("url_recurso", String.class),
                        r.get("texto_alternativo", String.class),
                        r.get("estado_moderacion", String.class),
                        r.get("motivo", String.class)));
    }

    public Optional<String> estado(DSLContext dsl, UUID socioId, UUID publicacionId) {
        return dsl.fetchOptional(
                        "SELECT estado FROM publicidad.publicacion_comercial WHERE id = ?::uuid AND socio_comercial_id = ?::uuid",
                        publicacionId,
                        socioId)
                .map(r -> r.get(0, String.class));
    }

    public Optional<String> bloquear(DSLContext dsl, UUID socioId, UUID publicacionId) {
        return dsl.fetchOptional(
                        """
                        SELECT estado FROM publicidad.publicacion_comercial
                         WHERE id = ?::uuid AND socio_comercial_id = ?::uuid FOR UPDATE
                        """,
                        publicacionId,
                        socioId)
                .map(r -> r.get(0, String.class));
    }

    public boolean existe(DSLContext dsl, UUID publicacionId, UUID fotoId) {
        return dsl.fetchExists(dsl.selectOne()
                .from("publicidad.publicacion_imagen")
                .where("id = ?::uuid AND publicacion_comercial_id = ?::uuid", fotoId, publicacionId));
    }

    public List<UUID> adicionales(DSLContext dsl, UUID publicacionId) {
        return dsl.fetch(
                        "SELECT id FROM publicidad.publicacion_imagen WHERE publicacion_comercial_id = ?::uuid AND quitada_en IS NULL",
                        publicacionId)
                .map(r -> r.get(0, UUID.class));
    }

    public Optional<Integer> primerLugarLibre(DSLContext dsl, UUID publicacionId, int tope) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT min(n) FROM generate_series(1, ?) n
                         WHERE NOT EXISTS (SELECT 1 FROM publicidad.publicacion_imagen i
                                            WHERE i.publicacion_comercial_id = ?::uuid AND i.orden = n
                                              AND i.quitada_en IS NULL)
                        """,
                        tope,
                        publicacionId)
                .get(0, Integer.class));
    }

    /** La pieza (PENDIENTE, del mismo anunciante y con el titulo del producto, que es lo que ve quien modera) y su lugar. */
    public void agregar(
            DSLContext dsl,
            UUID fotoId,
            UUID publicacionId,
            String objeto,
            String textoAlternativo,
            int lugar,
            OffsetDateTime ahora) {
        UUID pieza = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO publicidad.pieza_creativa
                    (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion, creada_en)
                SELECT ?::uuid, c.anunciante_id, c.titulo, ?, ?, 'IMAGEN', 'PENDIENTE', ?::timestamptz
                  FROM publicidad.publicacion_comercial p JOIN publicidad.pieza_creativa c ON c.id = p.pieza_creativa_id
                 WHERE p.id = ?::uuid
                """,
                pieza,
                textoAlternativo,
                objeto,
                ahora,
                publicacionId);
        dsl.execute(
                """
                INSERT INTO publicidad.publicacion_imagen
                    (id, publicacion_comercial_id, pieza_creativa_id, orden, texto_alternativo, creada_en)
                VALUES (?::uuid, ?::uuid, ?::uuid, ?, ?, ?::timestamptz)
                """,
                fotoId,
                publicacionId,
                pieza,
                lugar,
                textoAlternativo,
                ahora);
    }

    public void mover(DSLContext dsl, UUID publicacionId, UUID fotoId, int lugar) {
        dsl.execute(
                "UPDATE publicidad.publicacion_imagen SET orden = ? WHERE id = ?::uuid AND publicacion_comercial_id = ?::uuid",
                lugar,
                fotoId,
                publicacionId);
    }

    /** Baja logica: ningun servicio tiene DELETE sobre sus tablas. Libera el lugar y saca la pieza de la moderacion. */
    public void quitar(DSLContext dsl, UUID publicacionId, UUID fotoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE publicidad.publicacion_imagen SET quitada_en = ?::timestamptz
                 WHERE id = ?::uuid AND publicacion_comercial_id = ?::uuid AND quitada_en IS NULL
                """,
                ahora,
                fotoId,
                publicacionId);
    }
}
