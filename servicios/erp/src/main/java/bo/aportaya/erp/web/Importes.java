package bo.aportaya.erp.web;

import bo.aportaya.erp.web.generado.modelo.Dinero;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Un importe sale como cadena con dos decimales y su moneda (ADR-019, regla 91.1). */
final class Importes {

    static Dinero dinero(BigDecimal monto, String moneda) {
        return new Dinero()
                .monto(monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString())
                .moneda(Dinero.MonedaEnum.fromValue(moneda));
    }

    private Importes() {}
}
