package bo.aportaya.garantia.infraestructura;

import org.jooq.Condition;
import org.jooq.impl.DSL;

/** R-GAR-24 · para lo que ve la persona o su grupo: un expediente abierto solo no existe hasta que se confirma la deuda. */
final class ExpedientesConfirmados {

    static final Condition CONFIRMADO = DSL.condition("NOT garantia.fn_gar_sin_confirmar(registro_incumplimiento.id)");

    private ExpedientesConfirmados() {}
}
