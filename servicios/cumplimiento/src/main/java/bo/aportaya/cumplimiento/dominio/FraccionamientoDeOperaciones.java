package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * H3.S5.M3 · La tipologia de FRACCIONAMIENTO: varias operaciones por debajo del umbral que, sumadas dentro de la
 * ventana, lo alcanzan. Puro: todo lo que mide (umbral, minimo de operaciones, porcentaje, ventana) llega de la fila de
 * {@code regla_monitoreo_lft}; aca no hay un solo numero regulatorio (regla 97.5.4).
 *
 * <p>SUPUESTO sobre la lectura de la regla, a confirmar con el Oficial de Cumplimiento: una operacion cuenta para el
 * patron si esta por DEBAJO del umbral y es al menos {@code porcentaje_del_umbral} de el; el patron se da cuando hay al
 * menos {@code minimo_operaciones} de esas en la ventana y su suma alcanza el umbral.
 */
public final class FraccionamientoDeOperaciones {

    private static final Pattern VENTANA = Pattern.compile("^\\s*(\\d+)\\s*(dia|dias|mes|meses)\\s*$");

    private FraccionamientoDeOperaciones() {}

    /** @return la cantidad de dias de la ventana ({@code "3 dias"}, {@code "1 mes"} = 30), o vacio si no se entiende */
    public static Optional<Integer> diasDeLaVentana(String ventana) {
        if (ventana == null) {
            return Optional.empty();
        }
        var m = VENTANA.matcher(ventana.toLowerCase(java.util.Locale.ROOT));
        if (!m.matches()) {
            return Optional.empty();
        }
        int n = Integer.parseInt(m.group(1));
        return n <= 0 ? Optional.empty() : Optional.of(m.group(2).startsWith("mes") ? n * 30 : n);
    }

    public static OffsetDateTime inicioDeLaVentana(OffsetDateTime ahora, int dias) {
        return ahora.minus(dias, ChronoUnit.DAYS);
    }

    /**
     * @param montosUsd los montos de la ventana INCLUIDA la operacion que se acaba de observar
     * @return el hallazgo, o vacio si no hay patron
     */
    public static Optional<Hallazgo> evaluar(
            List<BigDecimal> montosUsd, BigDecimal umbralUsd, int minimoDeOperaciones, BigDecimal porcentajeDelUmbral) {
        if (umbralUsd == null || umbralUsd.signum() <= 0 || minimoDeOperaciones < 1) {
            return Optional.empty();
        }
        BigDecimal piso = umbralUsd.multiply(porcentajeDelUmbral == null ? BigDecimal.ZERO : porcentajeDelUmbral);
        var candidatas = montosUsd.stream()
                .filter(m -> m.compareTo(umbralUsd) < 0 && m.compareTo(piso) >= 0)
                .toList();
        BigDecimal suma = candidatas.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (candidatas.size() >= minimoDeOperaciones && suma.compareTo(umbralUsd) >= 0) {
            return Optional.of(new Hallazgo(candidatas.size(), suma));
        }
        return Optional.empty();
    }

    public record Hallazgo(int operaciones, BigDecimal suma) {}
}
