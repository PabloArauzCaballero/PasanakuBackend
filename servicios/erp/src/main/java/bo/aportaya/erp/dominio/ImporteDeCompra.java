package bo.aportaya.erp.dominio;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Lo que una compra admite hoy: bolivianos y hasta dos decimales. El plan de cuentas no tiene cuentas en otra moneda; cuando
 * Contabilidad defina el tipo de cambio, su fuente y la cuenta de la diferencia, se amplia aca (ADR-096).
 */
public final class ImporteDeCompra {

    private static final String MONEDA_CONTABLE = "BOB";

    private ImporteDeCompra() {}

    /** Por que no se admite, o vacio si se admite. No se redondea: se rechaza. */
    public static Optional<String> motivoDeRechazo(BigDecimal monto, String moneda) {
        if (!MONEDA_CONTABLE.equals(moneda)) {
            return Optional.of("Por ahora las compras se cargan solo en bolivianos (BOB), no en %s.".formatted(moneda));
        }
        return motivoPorElImporte(monto);
    }

    /** Solo el importe. Para pagar o cobrar un documento que ya existe: su moneda se decidio al cargarlo. */
    public static Optional<String> motivoPorElImporte(BigDecimal monto) {
        if (monto.signum() <= 0 || monto.stripTrailingZeros().scale() > 2) {
            return Optional.of("El importe tiene que ser mayor que cero y tener hasta dos decimales.");
        }
        return Optional.empty();
    }
}
