package bo.aportaya.nucleofinanciero.socios.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;

/**
 * Los tres numeros de la billetera del socio, armados SOLO desde el libro (regla 91.1.5, nunca un SUM sobre compras):
 *
 * <ul>
 *   <li>{@code disponible} = movimientos de la cuenta {@code SOCIO_COMERCIAL} − retenciones vigentes de ESA cuenta (la
 *       formula de {@code consultarSaldo}).
 *   <li>{@code enRetiro} = la parte de esas retenciones que es de retiros en curso (referencia {@code ORDEN_RETIRO}).
 *   <li>{@code porLiberar} = retenciones vigentes {@code COMPRA_A_ALIADO} con el socio, en las billeteras de quienes
 *       compraron: plata que todavia no es del socio.
 * </ul>
 *
 * <p>Un numero negativo, un retiro mayor que lo retenido o monedas mezcladas no se «arreglan»: el libro esta
 * inconsistente y se dice (excepcion), en vez de mostrarle al socio una cifra que nadie puede reconstruir.
 */
public record SaldoDeSocio(Dinero disponible, Dinero porLiberar, Dinero enRetiro) {

    public static SaldoDeSocio sinCuenta(Moneda moneda, Dinero porLiberar) {
        return de(Dinero.cero(moneda), Dinero.cero(moneda), Dinero.cero(moneda), porLiberar);
    }

    /**
     * @param movimientos Σ creditos − Σ debitos de la cuenta del socio
     * @param retenidoDeLaCuenta Σ retenciones vigentes de la cuenta del socio (todas)
     * @param enRetiro Σ retenciones vigentes de la cuenta del socio que son de una orden de retiro
     * @param porLiberar Σ retenciones vigentes COMPRA_A_ALIADO del socio
     */
    public static SaldoDeSocio de(Dinero movimientos, Dinero retenidoDeLaCuenta, Dinero enRetiro, Dinero porLiberar) {
        Moneda moneda = movimientos.moneda();
        if (retenidoDeLaCuenta.moneda() != moneda || enRetiro.moneda() != moneda || porLiberar.moneda() != moneda) {
            throw new IllegalStateException("La billetera del socio mezcla monedas: el libro esta inconsistente");
        }
        if (negativo(retenidoDeLaCuenta) || negativo(enRetiro) || negativo(porLiberar)) {
            throw new IllegalStateException("Una retencion negativa no existe: el libro esta inconsistente");
        }
        if (enRetiro.esMayorQue(retenidoDeLaCuenta)) {
            throw new IllegalStateException("Lo que esta en retiro supera lo retenido: el libro esta inconsistente");
        }
        Dinero disponible = movimientos.menos(retenidoDeLaCuenta);
        if (negativo(disponible)) {
            throw new IllegalStateException("La cuenta del socio quedo en negativo: el libro esta inconsistente");
        }
        return new SaldoDeSocio(disponible, porLiberar, enRetiro);
    }

    /** Con la cuenta en revision nada se puede retirar; lo demas no cambia. */
    public SaldoDeSocio sinDisponible() {
        return new SaldoDeSocio(Dinero.cero(disponible.moneda()), porLiberar, enRetiro);
    }

    private static boolean negativo(Dinero d) {
        return d.monto().signum() < 0;
    }
}
