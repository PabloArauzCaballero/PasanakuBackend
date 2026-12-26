package bo.aportaya.publicidad.infraestructura;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Que archivo tiene una pieza y que fotos muestra una publicacion (CU-147). Solo lectura. */
@Component
public class ImagenesDeLaTiendaRepositorio {

    /**
     * El recurso de una pieza APROBADA de una publicacion que sigue en la tienda (a la venta o en pausa) de un negocio
     * ACTIVO, de portada, como foto adicional o la que tenia cuando alguien lo compro. Retirado el producto o suspendido el negocio, su foto deja de salir para
     * todos: quien ya compro conserva el titulo, el importe y el estado de su compra, sin la imagen.
     */
    public Optional<String> publicada(DSLContext dsl, UUID piezaId) {
        return dsl.fetchOptional(
                        """
                        SELECT c.url_recurso FROM publicidad.pieza_creativa c
                         WHERE c.id = ?::uuid AND c.tipo_recurso = 'IMAGEN' AND c.estado_moderacion = 'APROBADA'
                           AND EXISTS (SELECT 1 FROM publicidad.publicacion_comercial p
                                         JOIN publicidad.socio_comercial s
                                           ON s.id = p.socio_comercial_id AND s.estado = 'ACTIVO'
                                        WHERE p.estado IN ('PUBLICADA', 'PAUSADA')
                                          AND (p.pieza_creativa_id = c.id
                                               OR p.id IN (SELECT v.publicacion_comercial_id
                                                             FROM publicidad.compra_a_aliado v
                                                            WHERE v.pieza_creativa_id = c.id)
                                               OR p.id IN (SELECT i.publicacion_comercial_id
                                                             FROM publicidad.publicacion_imagen i
                                                            WHERE i.pieza_creativa_id = c.id AND i.quitada_en IS NULL)))
                        """,
                        piezaId)
                .map(f -> f.get(0, String.class));
    }

    /** El recurso de una pieza en cualquier estado: solo para quien modera. */
    public Optional<String> deModeracion(DSLContext dsl, UUID piezaId) {
        return dsl.fetchOptional(
                        "SELECT url_recurso FROM publicidad.pieza_creativa WHERE id = ?::uuid AND tipo_recurso = 'IMAGEN'",
                        piezaId)
                .map(f -> f.get(0, String.class));
    }

    /** Las adicionales APROBADAS de una publicacion, en su orden. */
    public List<Foto> adicionales(DSLContext dsl, UUID publicacionId) {
        return dsl.fetch(
                        """
                        SELECT c.id, c.url_recurso, i.texto_alternativo
                          FROM publicidad.publicacion_imagen i
                          JOIN publicidad.pieza_creativa c ON c.id = i.pieza_creativa_id AND c.estado_moderacion = 'APROBADA'
                         WHERE i.publicacion_comercial_id = ?::uuid AND i.quitada_en IS NULL
                         ORDER BY i.orden, i.id
                        """,
                        publicacionId)
                .map(f -> new Foto(
                        f.get("id", UUID.class),
                        f.get("url_recurso", String.class),
                        f.get("texto_alternativo", String.class)));
    }

    public record Foto(UUID piezaId, String recurso, String textoAlternativo) {}
}
