package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;

/**
 * La cotizacion con que se mide una operacion en bolivianos: cuantos bolivianos vale un dolar, de que dia y de donde salio.
 *
 * <p>Es el UNICO lugar que convierte (condicion 102). Se divide por la oficial en vez de guardar una inversa redondeada. Redondeo
 * declarado: a 2 decimales, al par (HALF_EVEN); el residuo no se reparte, es un importe de referencia y no plata que se mueva.
 * Que cotizacion corresponde (compra, venta u oficial unica) lo define Cumplimiento y se elige en un solo lugar tambien:
 * {@code CotizacionDelDolarRepositorio}.
 *
 * @param id la fila del catalogo: si se la corrige, por ella se encuentra lo que hay que volver a medir (R-UIF-23). Nula en lo
 *     medido antes de guardarla
 */
public record CotizacionDelDolar(UUID id, BigDecimal bolivianosPorDolar, LocalDate fecha, String fuente) {

    private static final int DECIMALES = 2;

    public CotizacionDelDolar {
        if (bolivianosPorDolar == null || bolivianosPorDolar.signum() <= 0) {
            throw new IllegalArgumentException("Sin tipo de cambio no hay conversion reproducible (R-UIF-04)");
        }
    }

    public EnDolares convertir(BigDecimal bolivianos) {
        return new EnDolares(bolivianos.divide(bolivianosPorDolar, DECIMALES, RoundingMode.HALF_EVEN), this);
    }

    /** Un importe ya medido. {@code cotizacion} es nula si la operacion era en dolares: no hubo nada que convertir. */
    public record EnDolares(BigDecimal monto, CotizacionDelDolar cotizacion) {

        public static EnDolares sinConvertir(BigDecimal dolares) {
            return new EnDolares(dolares.setScale(DECIMALES, RoundingMode.HALF_EVEN), null);
        }

        /** Lo que se guarda como tipo de cambio aplicado: bolivianos por dolar, o uno si ya era en dolares. */
        public BigDecimal tasa() {
            return cotizacion == null ? BigDecimal.ONE : cotizacion.bolivianosPorDolar();
        }

        public UUID cotizacionId() {
            return cotizacion == null ? null : cotizacion.id();
        }
    }
}
