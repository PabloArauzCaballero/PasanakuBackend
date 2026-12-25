package bo.aportaya.publicidad.socios.infraestructura;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** PROVISORIO de T2: las sucursales de E3 detras del puerto de E7. La definitiva la escriben E3 y E7. */
@Component
public class SucursalesPorTabla implements SucursalesDelSocio {

    @Override
    public Set<UUID> delSocio(DSLContext dsl, UUID socioId, Set<UUID> pedidas) {
        return new HashSet<>(dsl.fetch(
                        "SELECT id FROM publicidad.sucursal_socio WHERE socio_comercial_id = ? AND id = ANY(?)",
                        socioId,
                        pedidas.toArray(UUID[]::new))
                .getValues("id", UUID.class));
    }
}
