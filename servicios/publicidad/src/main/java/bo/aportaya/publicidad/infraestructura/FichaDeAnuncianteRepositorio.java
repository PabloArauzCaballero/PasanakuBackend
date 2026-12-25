package bo.aportaya.publicidad.infraestructura;

import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** CU-183 · lo que hay que saber de la cuenta y de la imagen antes de armar el anuncio. */
@Component
public class FichaDeAnuncianteRepositorio {

    /** La imagen cuenta como aprobada solo si ademas es DE ese anunciante y se subio como archivo. */
    public Optional<Ficha> de(DSLContext dsl, UUID cuentaId, UUID piezaId) {
        return dsl.fetchOptional(
                        """
                        SELECT cu.moneda, (an.socio_comercial_id IS NOT NULL) AS con_pagina,
                               EXISTS (SELECT 1 FROM publicidad.pieza_creativa p
                                        WHERE p.id = ? AND p.anunciante_id = an.id AND p.estado_moderacion = 'APROBADA'
                                          AND starts_with(p.url_recurso, 'publicidad/anuncios/')) AS imagen_aprobada
                          FROM publicidad.cuenta_publicitaria cu
                          JOIN publicidad.anunciante an ON an.id = cu.anunciante_id
                         WHERE cu.id = ?
                        """,
                        piezaId,
                        cuentaId)
                .map(f -> new Ficha(
                        f.get("moneda", String.class),
                        f.get("con_pagina", Boolean.class),
                        f.get("imagen_aprobada", Boolean.class)));
    }

    public record Ficha(String moneda, boolean tienePaginaEnLaTienda, boolean imagenAprobada) {}
}
