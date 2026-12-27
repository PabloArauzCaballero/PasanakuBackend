package bo.aportaya.nucleofinanciero.dominio;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * CU-192 · como esta una operacion frente al mayor. De la peor a la mejor: el orden decide la situacion de una operacion con
 * varios movimientos.
 */
public enum SituacionContable {
    /** Ese tipo de movimiento genera asiento y este no lo tiene. */
    SIN_ASIENTO,
    /** Tiene asiento, pero por otro importe o en otra moneda: el mayor y la billetera dicen cosas distintas. */
    ASIENTO_NO_COINCIDE,
    /** Contabilidad todavia no definio el asiento de ese tipo (C-3 y C-5 del inventario): no es una falla puntual. */
    SIN_REGLA_CONTABLE,
    ASENTADA,
    /** El libro no conoce plata movida por esa operacion. */
    SIN_MOVIMIENTO;

    /**
     * Los tipos sin asiento definido. Es una lista cerrada a proposito: un tipo que no este aca se informa como
     * {@link #SIN_ASIENTO}. Cuando Contabilidad defina el asiento de uno, sale de esta lista.
     *
     * <p>La transferencia ya genera asiento y sigue aca por las viejas: la base no deja nacer una nueva sin el (R-CTB-12), asi
     * que una transferencia sin asiento es siempre anterior a la regla y no una falla que haya que buscar.
     */
    public static final List<String> TIPOS_SIN_REGLA = List.of("INVERSION", "RESCATE_INVERSION", "COMPRA_EN_MERCADO");

    /** Las que se listan para revisar: las otras dos estan bien o no tienen nada que mirar. */
    public boolean seRevisa() {
        return this == SIN_ASIENTO || this == ASIENTO_NO_COINCIDE || this == SIN_REGLA_CONTABLE;
    }

    /**
     * @param coincide vacio si no hay asiento; si lo hay, si es por el mismo importe y en la misma moneda
     * @param tipoQueManda el tipo del movimiento o, en un reverso, el del movimiento que deshace
     */
    public static SituacionContable de(Optional<Boolean> coincide, String tipoQueManda) {
        if (coincide.isPresent()) {
            return coincide.get() ? ASENTADA : ASIENTO_NO_COINCIDE;
        }
        return TIPOS_SIN_REGLA.contains(tipoQueManda) ? SIN_REGLA_CONTABLE : SIN_ASIENTO;
    }

    public static SituacionContable peorDe(Collection<SituacionContable> situaciones) {
        return situaciones.stream().min(java.util.Comparator.naturalOrder()).orElse(SIN_MOVIMIENTO);
    }
}
