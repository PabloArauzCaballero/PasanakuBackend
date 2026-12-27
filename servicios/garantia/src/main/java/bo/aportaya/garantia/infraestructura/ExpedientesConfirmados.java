package bo.aportaya.garantia.infraestructura;

import org.jooq.Condition;
import org.jooq.impl.DSL;

/** R-GAR-31 · para lo que ve la persona o su grupo: un expediente abierto solo no existe hasta que se confirma la deuda. */
final class ExpedientesConfirmados {

    static final Condition CONFIRMADO = DSL.condition("NOT garantia.fn_gar_sin_confirmar(registro_incumplimiento.id)");

    /**
     * Los que se anularon antes de confirmarse: a la persona nunca se le aviso y nunca los ve. El motivo de lista cerrada solo lo
     * escribe la apertura automatica, siempre antes del aviso.
     */
    static final Condition SIN_ANULAR_ANTES = DSL.condition("NOT EXISTS (SELECT 1 FROM"
            + " garantia.historial_estado_incumplimiento h WHERE h.registro_id = registro_incumplimiento.id"
            + " AND h.motivo_anulacion IS NOT NULL)");

    private ExpedientesConfirmados() {}
}
