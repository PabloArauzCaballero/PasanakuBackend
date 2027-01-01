package bo.aportaya.entregas.aplicacion;

import java.util.UUID;
import org.jooq.DSLContext;

/** Lo que un acto agrega en la MISMA transaccion de la emision: antes de mirar las precondiciones y despues de escribir. */
interface AlrededorDeLaEmision {

    AlrededorDeLaEmision NADA = new AlrededorDeLaEmision() {};

    default void antes(DSLContext dsl) {}

    default void despues(DSLContext dsl, UUID ordenNueva) {}
}
