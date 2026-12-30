package bo.aportaya.nucleofinanciero.dominio;

import java.util.Optional;

/** CU-192 · con que identificador nombra un operador una operacion, y que {@code origen_tipo} le puso la billetera. */
public enum ClaseDeOperacion {
    RECARGA("ORDEN_RECARGA"),
    RETIRO("ORDEN_RETIRO"),
    COMPRA("COMPRA_A_ALIADO"),
    APORTE("OBLIGACION_APORTE"),
    /** Se pide con el identificador del reembolso, que es el origen de su movimiento; el {@code origen_tipo} es el de la cuota. */
    REEMBOLSO("OBLIGACION_APORTE"),
    /** Las de antes de que el pozo saliera de la billetera solo tienen su asiento, con {@code origen_tipo = ENTREGA}. */
    ENTREGA("ENTREGA_FONDO"),
    TRANSFERENCIA("TRANSFERENCIA_P2P"),
    INVERSION("ORDEN_INVERSION"),
    RESCATE("RESCATE_INVERSION"),
    /** La transaccion de billetera misma. */
    MOVIMIENTO(null);

    private final String origenDeBilletera;

    ClaseDeOperacion(String origenDeBilletera) {
        this.origenDeBilletera = origenDeBilletera;
    }

    public Optional<String> origenDeBilletera() {
        return Optional.ofNullable(origenDeBilletera);
    }

    /**
     * La clase con la que se vuelve de un movimiento a su operacion. Un reverso, una devolucion o un ajuste no tienen una
     * operacion propia que abrir: se nombran por el movimiento.
     */
    public static ClaseDeOperacion delMovimiento(String tipo) {
        return switch (tipo) {
            case "RECARGA" -> RECARGA;
            case "RETIRO" -> RETIRO;
            case "COMPRA_A_ALIADO" -> COMPRA;
            case "APORTE_A_GRUPO", "RECARGO_MORA" -> APORTE;
            case "ENTREGA_DE_FONDO" -> ENTREGA;
            case "TRANSFERENCIA_P2P" -> TRANSFERENCIA;
            case "INVERSION" -> INVERSION;
            case "RESCATE_INVERSION" -> RESCATE;
            default -> MOVIMIENTO;
        };
    }
}
