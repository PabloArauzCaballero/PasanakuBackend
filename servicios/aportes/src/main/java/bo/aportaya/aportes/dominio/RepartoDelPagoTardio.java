package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;

/**
 * H3.S1.M6 · a donde va un pago confirmado que llega cuando la cuota ya no lo admite (despues del corte, o por mas de lo
 * que falta). La regla es una sola y no deja nada sin aplicar:
 *
 * <ol>
 *   <li>primero la <b>deuda con el fondo de garantia</b> de esa persona, si la hay (H3.S3: el fondo cubrio por ella);
 *   <li>despues la <b>cuota pendiente</b>, hasta lo que falta;
 *   <li>lo que sobre queda <b>a favor de la persona</b> en su billetera (D22: lo que vuelve a la persona va a la billetera,
 *       la salida al banco es el retiro con step-up).
 * </ol>
 *
 * <p>Invariante: {@code aFondo + aCuota + aFavor == pagado} siempre; ninguna parte es negativa. Es aritmetica exacta de
 * {@link Dinero}: no hay redondeo ni residuo que asignar (la division entre tres destinos es por prioridad, no por
 * proporcion). Supuesto de producto <b>a confirmar con Pablo</b>: ese orden de prioridad.
 */
public record RepartoDelPagoTardio(Dinero aFondo, Dinero aCuota, Dinero aFavor) {

    public static RepartoDelPagoTardio repartir(Dinero pagado, Dinero deudaConElFondo, Dinero pendienteDeLaCuota) {
        if (pagado.esNegativo() || deudaConElFondo.esNegativo() || pendienteDeLaCuota.esNegativo()) {
            throw new IllegalArgumentException(
                    "Ni el pago, ni la deuda con el fondo, ni lo pendiente pueden ser negativos.");
        }
        Dinero aFondo = menor(pagado, deudaConElFondo);
        Dinero resto = pagado.menos(aFondo);
        Dinero aCuota = menor(resto, pendienteDeLaCuota);
        Dinero aFavor = resto.menos(aCuota);
        return new RepartoDelPagoTardio(aFondo, aCuota, aFavor);
    }

    private static Dinero menor(Dinero a, Dinero b) {
        return a.esMayorQue(b) ? b : a;
    }
}
