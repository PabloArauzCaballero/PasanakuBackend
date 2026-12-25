package bo.aportaya.publicidad.socios.dominio;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Que puede hacer cada quien EN un socio (ADR-065, CU-145 a CU-150). Los cuatro primeros son el {@code rol} del
 * {@code representante_socio_comercial}; {@link #OPERADOR} no se guarda: es el operador del backoffice que entra por el
 * permiso alternativo {@code PUBLICIDAD_ANUNCIANTES} a las rutas que lo admiten, y puede lo que puede un ADMIN.
 *
 * <p>E7: el rol es una PLANTILLA de permisos; cada ruta pregunta por un {@link PermisoDelSocio} en
 * {@link AccesoDelSocio}, no compara nombres de rol. Que alguien no tenga
 * vinculo con el socio NO se expresa aca: eso es un 404 (BOLA), lo resuelve {@code RolesDelSocio}.
 */
public enum RolDelSocio {
    ADMIN(EnumSet.allOf(PermisoDelSocio.class)),
    VENTAS(EnumSet.of(
            PermisoDelSocio.PRODUCTOS_VER,
            PermisoDelSocio.PRODUCTOS_EDITAR,
            PermisoDelSocio.PRODUCTOS_PUBLICAR,
            PermisoDelSocio.SUCURSALES_VER,
            PermisoDelSocio.VENTAS_VER,
            PermisoDelSocio.VENTAS_ENTREGAR,
            PermisoDelSocio.BILLETERA_VER,
            PermisoDelSocio.RESENAS_VER,
            PermisoDelSocio.SUGERENCIAS_VER,
            PermisoDelSocio.SUGERENCIAS_GESTIONAR,
            PermisoDelSocio.ANALITICA_VER,
            PermisoDelSocio.PERFIL_VER)),
    ATENCION(EnumSet.of(
            PermisoDelSocio.VENTAS_ENTREGAR,
            PermisoDelSocio.RESENAS_VER,
            PermisoDelSocio.RESENAS_RESPONDER,
            PermisoDelSocio.SUGERENCIAS_VER,
            PermisoDelSocio.SUGERENCIAS_GESTIONAR,
            PermisoDelSocio.CHAT_ATENDER,
            PermisoDelSocio.ANALITICA_VER,
            PermisoDelSocio.PERFIL_VER)),
    /** E7: los permisos se eligen uno por uno y viven en {@code permiso_usuario_socio}. */
    A_MEDIDA(EnumSet.noneOf(PermisoDelSocio.class)),
    OPERADOR(EnumSet.allOf(PermisoDelSocio.class));

    private final Set<PermisoDelSocio> permisos;

    RolDelSocio(Set<PermisoDelSocio> permisos) {
        this.permisos = Collections.unmodifiableSet(permisos);
    }

    /**
     * Los permisos de la plantilla (E7). Equivalen a lo que cada rol podia ANTES de los permisos por accion: nadie perdio
     * acceso al migrar. Por eso ATENCION conserva VENTAS_ENTREGAR (CU-139 dejaba confirmar a cualquier representante).
     */
    public Set<PermisoDelSocio> permisos() {
        return permisos;
    }

    /** El rol guardado en la base; un vinculo sin rol (los de CU-139 previos a la Ola 2) no entra al portal. */
    public static Optional<RolDelSocio> delVinculo(String rol) {
        if (rol == null) {
            return Optional.empty();
        }
        return switch (rol.trim()) {
            case "ADMIN" -> Optional.of(ADMIN);
            case "VENTAS" -> Optional.of(VENTAS);
            case "ATENCION" -> Optional.of(ATENCION);
            case "A_MEDIDA" -> Optional.of(A_MEDIDA);
            default -> Optional.empty();
        };
    }
}
