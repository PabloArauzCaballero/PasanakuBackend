package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;

/**
 * F3.S1.M6 · a donde va un pago que llega despues del corte: PRIMERO a la deuda con el fondo (si la hay), despues a la
 * cuota pendiente y lo que sobre queda como credito en la billetera (D22). Nunca queda dinero sin aplicar: la suma de
 * las tres partes es siempre el pago. Funcion pura.
 */
public final class AplicacionDelPagoTardio {

    public record Reparto(Dinero aLaDeudaConElFondo, Dinero aLaCuota, Dinero aLaBilletera) {
        public Dinero total() {
            return aLaDeudaConElFondo.mas(aLaCuota).mas(aLaBilletera);
        }
    }

    private AplicacionDelPagoTardio() {}

    public static Reparto repartir(Dinero pago, Dinero deudaConElFondo, Dinero cuotaPendiente) {
        if (pago.esNegativo() || deudaConElFondo.esNegativo() || cuotaPendiente.esNegativo()) {
            throw new IllegalArgumentException("Los importes no pueden ser negativos.");
        }
        if (pago.moneda() != deudaConElFondo.moneda() || pago.moneda() != cuotaPendiente.moneda()) {
            throw new IllegalArgumentException("El pago no se reparte entre monedas distintas sin tipo de cambio.");
        }
        Dinero aDeuda = pago.esMayorQue(deudaConElFondo) ? deudaConElFondo : pago;
        Dinero resto = pago.menos(aDeuda);
        Dinero aCuota = resto.esMayorQue(cuotaPendiente) ? cuotaPendiente : resto;
        Dinero aBilletera = resto.menos(aCuota);
        return new Reparto(aDeuda, aCuota, aBilletera);
    }
}
