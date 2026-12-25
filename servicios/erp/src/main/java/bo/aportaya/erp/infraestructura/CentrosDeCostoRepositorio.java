package bo.aportaya.erp.infraestructura;

import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los centros de costo en uso, para elegir uno. Son pocos y los carga la empresa: el tope es una defensa, no una pagina. */
@Component
public class CentrosDeCostoRepositorio {

    private static final int TOPE = 200;

    public List<Centro> activos(DSLContext dsl) {
        return dsl.fetch(
                        "SELECT id, codigo, nombre FROM erp.centro_costo WHERE activo ORDER BY nombre, id LIMIT ?",
                        TOPE)
                .map(f -> new Centro(
                        f.get("id", UUID.class), f.get("codigo", String.class), f.get("nombre", String.class)));
    }

    public record Centro(UUID id, String codigo, String nombre) {}
}
