package bo.aportaya.nucleofinanciero.dominio;

/** Por que una recarga que el banco cobro no se pudo sumar al saldo (R-BIL-42). */
public enum MotivoSinAcreditar {
    IMPORTE_DISTINTO("el importe cobrado no es el de la recarga"),
    LIMITE_SUPERADO("supera un tope de la persona en el dia en que pago"),
    BILLETERA_NO_OPERATIVA("la billetera esta cerrada o cerrandose"),
    ORDEN_CERRADA("la recarga ya estaba rechazada o devuelta"),
    SEGUNDO_PAGO("la recarga ya se habia pagado con otro cobro"),
    SIN_CUENTA_CONTABLE("esa moneda no tiene una cuenta donde asentarla");

    private final String texto;

    MotivoSinAcreditar(String texto) {
        this.texto = texto;
    }

    public String texto() {
        return texto;
    }

    /** La orden sigue esperando justo este pago: si el impedimento desaparece, se acredita como cualquier recarga. */
    public boolean esElPagoDeSuOrden() {
        return this == LIMITE_SUPERADO || this == BILLETERA_NO_OPERATIVA || this == SIN_CUENTA_CONTABLE;
    }
}
