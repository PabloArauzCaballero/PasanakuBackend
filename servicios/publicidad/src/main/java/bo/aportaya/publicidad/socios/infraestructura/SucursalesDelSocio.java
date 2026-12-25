package bo.aportaya.publicidad.socios.infraestructura;

import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/** Si unas sucursales (CU-168) son de ESTE negocio, antes de limitarle el acceso a alguien (CU-145). */
public interface SucursalesDelSocio {

    /** De las pedidas, las que existen y son de ese negocio. */
    Set<UUID> delSocio(DSLContext dsl, UUID socioId, Set<UUID> pedidas);
}
