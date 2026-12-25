package bo.aportaya.publicidad.socios.infraestructura;

import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@link SucursalesDelSocio} sobre {@code sucursal_socio} (CU-168): una cerrada sigue siendo del negocio. */
@Component
public class SucursalesDelSocioRepositorio implements SucursalesDelSocio {

    @Override
    public Set<UUID> delSocio(DSLContext dsl, UUID socioId, Set<UUID> pedidas) {
        return Set.copyOf(dsl.fetch(
                        "SELECT id FROM publicidad.sucursal_socio WHERE socio_comercial_id = ?::uuid AND id = ANY (?::uuid[])",
                        socioId,
                        pedidas.toArray(UUID[]::new))
                .getValues("id", UUID.class));
    }
}
