package bo.aportaya.publicidad.socios.dominio;

import java.util.Optional;

/**
 * Que puede hacer cada quien EN un socio (ADR-065, CU-145 a CU-150). Los tres primeros son el {@code rol} del
 * {@code representante_socio_comercial}; {@link #OPERADOR} no se guarda: es el operador del backoffice que entra por el
 * permiso alternativo {@code PUBLICIDAD_ANUNCIANTES} a las rutas que lo admiten, y puede lo que puede un ADMIN.
 *
 * <p>Una sola tabla de capacidades: cada ruta pregunta {@code puede...}, no compara nombres de rol. Que alguien no tenga
 * vinculo con el socio NO se expresa aca: eso es un 404 (BOLA), lo resuelve {@code RolesDelSocio}.
 */
public enum RolDelSocio {
    ADMIN,
    VENTAS,
    ATENCION,
    OPERADOR;

    /** El rol guardado en la base; un vinculo sin rol (los de CU-139 previos a la Ola 2) no entra al portal. */
    public static Optional<RolDelSocio> delVinculo(String rol) {
        if (rol == null) {
            return Optional.empty();
        }
        return switch (rol.trim()) {
            case "ADMIN" -> Optional.of(ADMIN);
            case "VENTAS" -> Optional.of(VENTAS);
            case "ATENCION" -> Optional.of(ATENCION);
            default -> Optional.empty();
        };
    }

    /** Invitar, cambiar rol, revocar y editar el perfil (CU-145, CU-146). */
    public boolean administra() {
        return this == ADMIN || this == OPERADOR;
    }

    /** Productos y catalogo (CU-144, CU-147): ATENCION no. */
    public boolean gestionaProductos() {
        return this != ATENCION;
    }

    /** Ventas (CU-148, lado publicidad): ATENCION no. */
    public boolean veVentas() {
        return this != ATENCION;
    }

    /** Confirmar una entrega (CU-167): libera dinero, ATENCION no. */
    public boolean confirmaEntregas() {
        return this == ADMIN || this == VENTAS;
    }

    /** Responder resenas (CU-150): VENTAS no. */
    public boolean respondeResenas() {
        return this != VENTAS;
    }

    /** Si es un rol que se guarda en un vinculo (el operador no). */
    public boolean esDelPortal() {
        return this != OPERADOR;
    }
}
