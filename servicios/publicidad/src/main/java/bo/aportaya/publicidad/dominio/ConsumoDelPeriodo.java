package bo.aportaya.publicidad.dominio;

import bo.aportaya.publicidad.dominio.LineasDeFactura.ConsumoDeCampana;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Lo que una cuenta publicitaria gasto en un mes, en la moneda de la cuenta.
 *
 * <p>El costo se guarda con cuatro decimales porque una impresion suelta cuesta fracciones de centavo. La factura, en
 * cambio, va al centavo: el redondeo se hace **una sola vez, sobre el total**. Redondear cada impresion y despues sumar
 * convertiria un error de milesimas en uno de bolivianos sobre millones de entregas.
 */
public record ConsumoDelPeriodo(BigDecimal bruto) {

    private static final int CENTAVOS = 2;

    public static ConsumoDelPeriodo de(List<ConsumoDeCampana> porCampana) {
        return new ConsumoDelPeriodo(
                porCampana.stream().map(ConsumoDeCampana::consumo).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** El total facturable, al centavo. */
    public BigDecimal aFacturar() {
        return bruto().setScale(CENTAVOS, RoundingMode.HALF_UP);
    }

    /** Cierto si no hubo consumo: no hay obligacion de facturar cero. */
    public boolean estaVacio() {
        return aFacturar().signum() <= 0;
    }
}
