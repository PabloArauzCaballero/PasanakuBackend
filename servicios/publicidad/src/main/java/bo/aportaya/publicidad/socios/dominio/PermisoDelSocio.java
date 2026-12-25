package bo.aportaya.publicidad.socios.dominio;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/**
 * Lo que un usuario puede hacer EN un negocio, accion por accion (E7, CU-145). Es la lista cerrada que tambien exige la
 * base ({@code ck_permiso_usuario_socio_permiso}). Un permiso de edicion trae el de ver: nadie edita a ciegas.
 */
public enum PermisoDelSocio {
    PRODUCTOS_VER(null),
    PRODUCTOS_EDITAR(PRODUCTOS_VER),
    PRODUCTOS_PUBLICAR(PRODUCTOS_VER),
    SUCURSALES_VER(null),
    SUCURSALES_GESTIONAR(SUCURSALES_VER),
    VENTAS_VER(null),
    VENTAS_ENTREGAR(VENTAS_VER),
    BILLETERA_VER(null),
    BILLETERA_RETIRAR(BILLETERA_VER),
    /** Cambiar a que cuenta va el dinero: aparte de retirar, para que nadie de uno creyendo que da el otro. */
    CUENTA_BANCARIA_GESTIONAR(BILLETERA_VER),
    RESENAS_VER(null),
    RESENAS_RESPONDER(RESENAS_VER),
    SUGERENCIAS_VER(null),
    SUGERENCIAS_GESTIONAR(SUGERENCIAS_VER),
    CHAT_ATENDER(null),
    ANALITICA_VER(null),
    PERFIL_VER(null),
    PERFIL_EDITAR(PERFIL_VER),
    PUBLICIDAD_GESTIONAR(null),
    USUARIOS_ADMINISTRAR(null);

    /**
     * El dinero es de TODO el negocio: no hay saldo por sucursal. Quien trabaja solo en algunas no lo ve, no lo retira ni
     * cambia a que cuenta va ({@link AccesoDelSocio}).
     */
    public static final Set<PermisoDelSocio> DE_DINERO =
            Set.copyOf(EnumSet.of(BILLETERA_VER, BILLETERA_RETIRAR, CUENTA_BANCARIA_GESTIONAR));

    private final PermisoDelSocio requiere;

    PermisoDelSocio(PermisoDelSocio requiere) {
        this.requiere = requiere;
    }

    /** Los pedidos mas los de ver que necesitan. */
    public static Set<PermisoDelSocio> completar(Collection<PermisoDelSocio> pedidos) {
        Set<PermisoDelSocio> todos = EnumSet.noneOf(PermisoDelSocio.class);
        for (PermisoDelSocio p : pedidos) {
            todos.add(p);
            if (p.requiere != null) {
                todos.add(p.requiere);
            }
        }
        return todos;
    }
}
