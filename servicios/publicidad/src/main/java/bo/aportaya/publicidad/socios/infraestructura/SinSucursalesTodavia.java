package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.SucursalesDelSocio;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * DOBLE DECLARADO (regla 65) de {@link SucursalesDelSocio} mientras no exista la tabla de sucursales. Falla cerrado:
 * ninguna sucursal es del negocio, asi que limitar a alguien por sucursal responde 422 AP-CU145-14 y todos quedan con
 * alcance a todo el negocio. El lote de sucursales lo reemplaza por su lectura (y borra esta clase).
 */
@Component
public class SinSucursalesTodavia implements SucursalesDelSocio {

    @Override
    public Set<UUID> delSocio(DSLContext dsl, UUID socioId, Set<UUID> pedidas) {
        return Set.of();
    }
}
