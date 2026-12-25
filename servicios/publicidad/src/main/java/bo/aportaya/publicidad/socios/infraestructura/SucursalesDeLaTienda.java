package bo.aportaya.publicidad.socios.infraestructura;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** {@link SucursalesDelSocio} sobre {@code sucursal_socio} (CU-168): tambien las inactivas, que siguen siendo del negocio. */
@Component
public class SucursalesDeLaTienda implements SucursalesDelSocio {

    @Override
    public Set<UUID> delSocio(DSLContext dsl, UUID socioId, Set<UUID> pedidas) {
        return new HashSet<>(dsl.fetch(
                        """
                        SELECT id FROM publicidad.sucursal_socio
                         WHERE socio_comercial_id = ?::uuid AND id::text = ANY (string_to_array(?, ','))
                        """,
                        socioId,
                        pedidas.stream().map(UUID::toString).collect(Collectors.joining(",")))
                .map(f -> f.get(0, UUID.class)));
    }
}
