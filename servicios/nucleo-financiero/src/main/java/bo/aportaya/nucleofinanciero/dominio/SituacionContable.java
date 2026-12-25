package bo.aportaya.nucleofinanciero.dominio;

import java.util.Collection;
import java.util.List;

/**
 * CU-192 · como esta una operacion frente al mayor. De la peor a la mejor: el orden decide la situacion de una operacion con
 * varios movimientos.
 */
public enum SituacionContable {
    /** Ese tipo de movimiento genera asiento y este no lo tiene. */
    SIN_ASIENTO,
    /** Contabilidad todavia no definio el asiento de ese tipo (C-3 y C-5 del inventario): no es una falla puntual. */
    SIN_REGLA_CONTABLE,
    ASENTADA,
    /** El libro no conoce plata movida por esa operacion. */
    SIN_MOVIMIENTO;

    /**
     * Los tipos sin asiento definido. Es una lista cerrada a proposito: un tipo que no este aca se informa como
     * {@link #SIN_ASIENTO}. Cuando Contabilidad defina el asiento de uno, sale de esta lista.
     */
    public static final List<String> TIPOS_SIN_REGLA =
            List.of("TRANSFERENCIA_P2P", "INVERSION", "RESCATE_INVERSION", "COMPRA_EN_MERCADO");

    /** @param tipoQueManda el tipo del movimiento o, en un reverso, el del movimiento que deshace */
    public static SituacionContable de(boolean conAsiento, String tipoQueManda) {
        if (conAsiento) {
            return ASENTADA;
        }
        return TIPOS_SIN_REGLA.contains(tipoQueManda) ? SIN_REGLA_CONTABLE : SIN_ASIENTO;
    }

    public static SituacionContable peorDe(Collection<SituacionContable> situaciones) {
        return situaciones.stream().min(java.util.Comparator.naturalOrder()).orElse(SIN_MOVIMIENTO);
    }
}
