package bo.aportaya.publicidad.socios.dominio;

import java.util.Set;
import java.util.UUID;

/**
 * Lo que una persona puede en UN negocio, leido de la base en este pedido (E7, CU-145). Es el unico punto de decision:
 * toda operacion del portal pide su permiso con {@link #exigir} y, si toca una sucursal, con {@link #exigirEnSucursal}.
 *
 * @param todasLasSucursales sin limite por sucursal
 * @param sucursales las elegidas, vacio con {@code todasLasSucursales}
 */
public record AccesoDelSocio(
        RolDelSocio rol, Set<PermisoDelSocio> permisos, boolean todasLasSucursales, Set<UUID> sucursales) {

    public AccesoDelSocio {
        permisos = Set.copyOf(permisos);
        sucursales = todasLasSucursales ? Set.of() : Set.copyOf(sucursales);
    }

    /** El acceso completo de una plantilla (o del operador), sin limite de sucursal. */
    public static AccesoDelSocio de(RolDelSocio rol) {
        return new AccesoDelSocio(rol, rol.permisos(), true, Set.of());
    }

    public boolean puede(PermisoDelSocio permiso) {
        return permisos.contains(permiso);
    }

    public boolean alcanza(UUID sucursalId) {
        return todasLasSucursales || sucursales.contains(sucursalId);
    }

    /** 403 con el codigo de la operacion si no tiene el permiso. */
    public AccesoDelSocio exigir(PermisoDelSocio permiso, String codigo) {
        if (!puede(permiso)) {
            throw ErrorDeSocio.rolInsuficiente(codigo);
        }
        return this;
    }

    /** El permiso (403) y la sucursal: una que no le toca es un 404, igual que una que no existe. */
    public AccesoDelSocio exigirEnSucursal(PermisoDelSocio permiso, UUID sucursalId, String codigo) {
        exigir(permiso, codigo);
        if (!alcanza(sucursalId)) {
            throw ErrorDeSocio.noEncontrado();
        }
        return this;
    }

    /** Si {@code otro} no puede nada que esta persona no pueda, ni en sucursales que no le tocan. */
    public boolean abarca(AccesoDelSocio otro) {
        return permisos.containsAll(otro.permisos)
                && (todasLasSucursales || (!otro.todasLasSucursales && sucursales.containsAll(otro.sucursales)));
    }

    public boolean esOperador() {
        return rol == RolDelSocio.OPERADOR;
    }

    /**
     * Compatibilidad con las operaciones de productos que todavia no piden su permiso puntual: exige los tres, para que
     * un usuario a medida nunca pueda por aca mas de lo que le dieron.
     */
    public boolean gestionaProductos() {
        return puede(PermisoDelSocio.PRODUCTOS_VER)
                && puede(PermisoDelSocio.PRODUCTOS_EDITAR)
                && puede(PermisoDelSocio.PRODUCTOS_PUBLICAR);
    }
}
