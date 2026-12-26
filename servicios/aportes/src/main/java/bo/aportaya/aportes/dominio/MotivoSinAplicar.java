package bo.aportaya.aportes.dominio;

/** Por que un pago que la pasarela confirmo no se pudo acreditar a la cuota (R-BIL-41). */
public enum MotivoSinAplicar {
    ORDEN_INEXISTENTE("no hay ninguna orden de cobro con esa referencia"),
    SIN_PAGADOR("la orden no declara quien paga"),
    IMPORTE_ILEGIBLE("el aviso no trae un importe que se pueda leer"),
    IMPORTE_DISTINTO("el monto o la moneda no coinciden con la orden"),
    ORDEN_YA_PAGADA("esa orden ya estaba pagada"),
    CUOTA_CERRADA("la cuota no admite este pago"),
    /** Se resuelve solo: si el debito del otro pago falla, la cuota se sigue debiendo y este pago la cubre. */
    PAGO_EN_PROCESO("la cuota se esta pagando con saldo");

    private final String texto;

    MotivoSinAplicar(String texto) {
        this.texto = texto;
    }

    public String texto() {
        return texto;
    }
}
