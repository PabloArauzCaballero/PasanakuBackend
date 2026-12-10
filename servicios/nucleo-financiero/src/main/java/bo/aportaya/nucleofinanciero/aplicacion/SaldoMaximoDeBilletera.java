package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * El saldo maximo que una billetera puede tener, por moneda (decision C de Pablo, 2026-12-10): la recarga que dejaria el
 * saldo por encima de este valor se RECHAZA antes de cobrar (AP-CU10-02), sin acreditacion parcial.
 *
 * <p>El VALOR no lo define el codigo: es un parametro financiero que da Pablo y todavia NO lo dio (regla 97.5.4: no se
 * infiere). Por eso es configuracion OBLIGATORIA y sin valor por defecto: sin {@code SALDO_MAXIMO_BILLETERA_BOB} y
 * {@code SALDO_MAXIMO_BILLETERA_USD} el servicio no arranca, y un valor ilegible o no positivo tampoco (regla 90.3.4).
 * Los valores de las pruebas son SINTETICOS y estan declarados como tales donde se construyen.
 */
@Component
public class SaldoMaximoDeBilletera {

    private final Dinero bob;
    private final Dinero usd;

    public SaldoMaximoDeBilletera(
            @Value("${aportaya.recarga.saldo-maximo.bob}") String bob,
            @Value("${aportaya.recarga.saldo-maximo.usd}") String usd) {
        this.bob = positivo("aportaya.recarga.saldo-maximo.bob", bob, Moneda.BOB);
        this.usd = positivo("aportaya.recarga.saldo-maximo.usd", usd, Moneda.USD);
    }

    /** El saldo maximo de una billetera en esa moneda. */
    public Dinero de(Moneda moneda) {
        return switch (moneda) {
            case BOB -> bob;
            case USD -> usd;
        };
    }

    private static Dinero positivo(String propiedad, String valor, Moneda moneda) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalStateException(
                    propiedad + " es obligatoria: el saldo maximo lo define Pablo, no el codigo");
        }
        Dinero dinero;
        try {
            dinero = Dinero.de(new BigDecimal(valor.trim()), moneda);
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalStateException(propiedad + " no es un importe decimal valido", e);
        }
        if (dinero.esCero() || dinero.esNegativo()) {
            throw new IllegalStateException(propiedad + " tiene que ser mayor que cero");
        }
        return dinero;
    }
}
