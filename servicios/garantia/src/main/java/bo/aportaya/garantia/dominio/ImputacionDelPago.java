package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;

/**
 * F3.S3.M3 · lo que el moroso paga se imputa PRIMERO a su deuda con el fondo; el excedente, y solo el excedente, va a
 * la cuota pendiente. Nunca queda dinero sin aplicar: {@code aLaDeuda + aLaCuota = pago}.
 */
public record ImputacionDelPago(Dinero pago, Dinero aLaDeuda, Dinero aLaCuota) {

    public static ImputacionDelPago de(Dinero pago, Dinero deudaConElFondo) {
        if (pago.esNegativo() || deudaConElFondo.esNegativo()) {
            throw new ErrorDeDominio("Ni el pago ni la deuda pueden ser negativos (regla 91.2.2).");
        }
        if (pago.moneda() != deudaConElFondo.moneda()) {
            throw new ErrorDeDominio("El pago y la deuda estan en monedas distintas: no se imputa sin tipo de cambio.");
        }
        Dinero aLaDeuda = pago.esMenorQue(deudaConElFondo) ? pago : deudaConElFondo;
        return new ImputacionDelPago(pago, aLaDeuda, pago.menos(aLaDeuda));
    }
}
