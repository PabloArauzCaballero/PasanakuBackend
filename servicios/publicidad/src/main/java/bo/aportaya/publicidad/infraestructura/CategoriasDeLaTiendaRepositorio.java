package bo.aportaya.publicidad.infraestructura;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * CU-140 · el catalogo interno de categorias de la tienda (R-PUB-09, semilla {@code 27-categorias-comerciales}).
 *
 * <p>Solo lectura. Una categoria inactiva no se ofrece en el carrusel ni se acepta como filtro (AP-CU140-03), pero
 * las ofertas que ya la tienen se siguen mostrando con ella.
 */
@Component
public class CategoriasDeLaTiendaRepositorio {

    /** Las activas, en el orden del carrusel; el codigo desempata dos con el mismo orden. */
    public List<Categoria> activas(DSLContext dsl) {
        return dsl.fetch(
                        """
                        SELECT codigo, nombre, orden, icono_clave
                          FROM publicidad.categoria_comercial
                         WHERE activa
                         ORDER BY orden, codigo""")
                .map(f -> new Categoria(
                        f.get("codigo", String.class),
                        f.get("nombre", String.class),
                        f.get("orden", Integer.class),
                        f.get("icono_clave", String.class)));
    }

    /** El id de la categoria ACTIVA con ese codigo; vacio si no existe o esta inactiva. */
    public Optional<UUID> activaPorCodigo(DSLContext dsl, String codigo) {
        return Optional.ofNullable(dsl.fetchOne(
                        "SELECT id FROM publicidad.categoria_comercial WHERE codigo = ? AND activa", codigo))
                .map(f -> f.get("id", UUID.class));
    }

    public record Categoria(String codigo, String nombre, int orden, String iconoClave) {}
}
