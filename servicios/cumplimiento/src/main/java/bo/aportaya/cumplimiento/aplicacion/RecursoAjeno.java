package bo.aportaya.cumplimiento.aplicacion;

/**
 * D4 (Pablo, 2026-12-08) · Quien actua sobre un recurso que no es suyo recibe lo mismo que si no existiera: un 404 sin
 * codigo nuevo (el de ruta inexistente, {@code AP-VAL-05}). No dice si la persona existe ni de quien es el recurso.
 * Cierra {@code ejec6-rls-otros-servicios} H6.S4.M4.
 */
public class RecursoAjeno extends RuntimeException {

    public RecursoAjeno() {
        super("Esa ruta no existe.");
    }
}
