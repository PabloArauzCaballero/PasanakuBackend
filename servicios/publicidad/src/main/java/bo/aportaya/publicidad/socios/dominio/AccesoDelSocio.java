package bo.aportaya.publicidad.socios.dominio;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lo que una persona puede en UN negocio, leido de la base en este pedido (E7, CU-145). Es el unico punto de decision:
 * toda operacion del portal pide su permiso con {@link #exigir} y, si toca una sucursal, con {@link #exigirEnSucursal}.
 *
 * <p>Sin todas las sucursales no hay ningun permiso de dinero, venga de la plantilla o de una fila guardada: se quita ACA,
 * al armar el acceso, para que valga en cada uso aunque a la persona le recorten sucursales despues.
 *
 * @param todasLasSucursales sin limite por sucursal
 * @param sucursales las elegidas, vacio con {@code todasLasSucursales}
 */
public record AccesoDelSocio(
        RolDelSocio rol, Set<PermisoDelSocio> permisos, boolean todasLasSucursales, Set<UUID> sucursales) {

    public AccesoDelSocio {
        permisos = todasLasSucursales
                ? Set.copyOf(permisos)
                : permisos.stream()
                        .filter(p -> !PermisoDelSocio.DE_DINERO.contains(p))
                        .collect(Collectors.toUnmodifiableSet());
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
}
