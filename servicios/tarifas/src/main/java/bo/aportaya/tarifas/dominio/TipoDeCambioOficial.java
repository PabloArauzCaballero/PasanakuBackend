package bo.aportaya.tarifas.dominio;

import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Una cotizacion OFICIAL de una moneda en otra, con su fecha y su fuente (D14, Pablo 2026-12-08: el tipo de cambio del
 * tarifario es el oficial del BCB, y se guarda con fecha y fuente en cada calculo).
 *
 * <p>Es un valor leido, nunca escrito aca: este servicio no inventa ni corrige cotizaciones (regla 97.5.4). La tasa es
 * «cuantas unidades de {@code destino} vale una unidad de {@code origen}» y respeta la precision de
 * {@code catalogo.tipo_cambio.tipo_cambio} (NUMERIC(12,6)): mas decimales que esos no son de la fuente.
 */
public record TipoDeCambioOficial(Moneda origen, Moneda destino, BigDecimal tasa, LocalDate fecha, String fuente) {

    /** Decimales de {@code catalogo.tipo_cambio.tipo_cambio}. */
    public static final int ESCALA_MAXIMA = 6;

    public TipoDeCambioOficial {
        Objects.requireNonNull(origen, "origen");
        Objects.requireNonNull(destino, "destino");
        Objects.requireNonNull(tasa, "tasa");
        Objects.requireNonNull(fecha, "fecha");
        if (origen == destino) {
            throw new IllegalArgumentException("no hay tipo de cambio de una moneda en si misma");
        }
        if (tasa.signum() <= 0) {
            throw new IllegalArgumentException("la tasa tiene que ser mayor que cero");
        }
        if (tasa.stripTrailingZeros().scale() > ESCALA_MAXIMA) {
            throw new IllegalArgumentException("la tasa trae mas de " + ESCALA_MAXIMA + " decimales");
        }
        if (fuente == null || fuente.isBlank()) {
            throw new IllegalArgumentException("la cotizacion no dice su fuente");
        }
    }

    /** Lo que se guarda en el desglose de un calculo: la fuente, la fecha y la tasa, para poder reconstruirlo despues. */
    public String detalle() {
        return fuente + " · " + fecha + " · 1 " + origen + " = " + tasa.toPlainString() + " " + destino;
    }
}
