package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Lo que se sabe de un anuncio, sin inventar lo que no se midio (ADR-087). Con cero vistas no hay porcentaje: un «0 %»
 * diria que nadie lo toco, cuando lo cierto es que nadie lo vio.
 *
 * @param admiteToques falso si el anunciante no tiene pagina en la tienda: el anuncio no abre nada y no hay que medir
 */
public record Desempeno(long vistas, long personas, boolean admiteToques, long toques, BigDecimal gastado) {

    private static final BigDecimal CIEN = BigDecimal.TEN.movePointRight(1);
    private static final int DECIMALES = 2;

    public boolean sinMedicion() {
        return vistas == 0;
    }

    public Optional<BigDecimal> porcentajeDeToques() {
        if (sinMedicion() || !admiteToques) {
            return Optional.empty();
        }
        return Optional.of(BigDecimal.valueOf(toques)
                .multiply(CIEN)
                .divide(BigDecimal.valueOf(vistas), DECIMALES, RoundingMode.HALF_UP));
    }
}
