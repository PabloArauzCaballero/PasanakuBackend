package bo.aportaya.cumplimiento.aplicacion;

/**
 * D4 (Pablo, 2026-12-08) · Quien actua sobre un recurso que no es suyo recibe lo mismo que si no existiera: un 404 sin
 * codigo nuevo (el de ruta inexistente, {@code AP-VAL-05}). No dice si la persona existe ni de quien es el recurso.
 * Cierra {@code ejec6-rls-otros-servicios} H6.S4.M4.
 */
public class RecursoAjeno extends RuntimeException {

    /** Los mismos roles que la politica de fila trata como privilegiados (`fn_seg_rol_privilegiado`). */
    private static final java.util.Set<String> PRIVILEGIADOS =
            java.util.Set.of("BACKOFFICE", "CUMPLIMIENTO", "AUDITOR");

    public RecursoAjeno() {
        super("Esa ruta no existe.");
    }

    /** Lanza {@link RecursoAjeno} si la sesion no es la de {@code duenoId} ni un rol privilegiado. */
    public static void exigirPropioOPrivilegiado(
            java.util.UUID duenoId, bo.aportaya.plataforma.dominio.ContextoSesion ctx) {
        if (!duenoId.equals(ctx.usuarioId()) && !PRIVILEGIADOS.contains(ctx.rol())) {
            throw new RecursoAjeno();
        }
    }
}
