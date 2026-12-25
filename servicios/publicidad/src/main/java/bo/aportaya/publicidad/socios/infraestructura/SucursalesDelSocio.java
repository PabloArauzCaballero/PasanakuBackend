package bo.aportaya.publicidad.socios.infraestructura;

import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Puerto hacia las sucursales del negocio (E7). Las modela otro lote; aca solo hace falta saber si unas sucursales son
 * de ESTE negocio antes de limitarle el acceso a alguien.
 */
public interface SucursalesDelSocio {

    /** De las pedidas, las que existen y son de ese negocio. */
    Set<UUID> delSocio(DSLContext dsl, UUID socioId, Set<UUID> pedidas);
}
