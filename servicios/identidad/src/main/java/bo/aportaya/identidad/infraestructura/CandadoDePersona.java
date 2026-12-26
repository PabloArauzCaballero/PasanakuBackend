package bo.aportaya.identidad.infraestructura;

import java.util.UUID;
import org.jooq.DSLContext;

/**
 * De a uno por persona: ingresar, cambiar una clave y cerrar sesiones. Un ingreso que ya empezo termina antes, y su sesion queda a
 * la vista de quien cierra; uno que llega despues lee la clave, los roles y el estado nuevos. Se suelta con la transaccion.
 *
 * <p>Lo toman todas las que cierran sesiones de una persona. Quien antes de cerrar lee la clave o escribe algo que tambien escribe
 * un ingreso (el autenticador, la recuperacion en curso) lo toma AL EMPEZAR: tomarlo despues podria trabarlos entre si.
 */
public final class CandadoDePersona {

    private CandadoDePersona() {}

    public static void tomar(DSLContext dsl, UUID usuarioId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "ingreso:" + usuarioId);
    }
}
