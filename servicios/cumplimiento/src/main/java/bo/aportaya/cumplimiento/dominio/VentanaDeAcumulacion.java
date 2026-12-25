package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * La acumulacion por ventana de los articulos 52 y 53 (R.A. UIF/050/2026), pura y reproducible.
 *
 * <p>La norma dice que la ventana empieza en «la operacion posterior a la ultima operacion que hubiera superado el
 * umbral». Por eso el reinicio es por OPERACION y no por dia: lo que la persona hace mas tarde, el mismo dia del cruce, ya
 * cuenta para la ventana nueva.
 *
 * <p>Lo ya registrado manda: el registro es inmutable, asi que toda operacion con registro cierra una ventana aunque un
 * aviso tardio cambie las cuentas de atras. Un tardio puede agregar un registro; nunca quita uno.
 */
public final class VentanaDeAcumulacion {

    private VentanaDeAcumulacion() {}

    /** Una operacion ya medida en dolares; la lista que se recorre va por fecha y, dentro del dia, como ocurrieron. */
    public record Operacion(UUID transaccionId, LocalDate fecha, BigDecimal montoUsd) {}

    /**
     * Lo que la ventana tenia cuando llego esta operacion.
     *
     * @param acumuladoPrevio lo que ya sumaba la ventana SIN esta operacion
     * @param desde el dia de la primera operacion de la ventana
     * @param cierreAnterior el registro que cerro la ventana anterior, si hubo
     */
    public record Medida(
            Operacion operacion, BigDecimal acumuladoPrevio, LocalDate desde, Optional<UUID> cierreAnterior) {}

    /**
     * Mide cada operacion contra su ventana.
     *
     * @param operaciones por fecha (si no, se rechazan), de una sola persona y de los conceptos que suman juntos
     * @param registradas transaccion → registro que ya existe para este umbral
     * @param umbralUsd el umbral que regia el dia de esa operacion; vacio si no regia ninguno
     */
    public static List<Medida> medir(
            List<Operacion> operaciones,
            Map<UUID, UUID> registradas,
            int ventanaDias,
            Function<Operacion, Optional<BigDecimal>> umbralUsd) {
        List<Medida> medidas = new ArrayList<>();
        int inicio = 0;
        Optional<UUID> cierre = Optional.empty();
        for (int i = 0; i < operaciones.size(); i++) {
            Operacion actual = operaciones.get(i);
            if (i > 0 && actual.fecha().isBefore(operaciones.get(i - 1).fecha())) {
                // Fuera de orden la ventana sumaria de mas y se reiniciaria antes de tiempo: faltarian registros.
                throw new IllegalArgumentException("las operaciones se miden ordenadas por fecha");
            }
            LocalDate primerDia = actual.fecha().minusDays(ventanaDias - 1L);
            int desde = inicio;
            while (operaciones.get(desde).fecha().isBefore(primerDia)) {
                desde++;
            }
            BigDecimal previo = BigDecimal.ZERO;
            for (int j = desde; j < i; j++) {
                previo = previo.add(operaciones.get(j).montoUsd());
            }
            medidas.add(new Medida(actual, previo, operaciones.get(desde).fecha(), cierre));

            BigDecimal total = previo.add(actual.montoUsd());
            boolean cruza =
                    umbralUsd.apply(actual).filter(u -> total.compareTo(u) >= 0).isPresent();
            UUID registro = registradas.get(actual.transaccionId());
            if (registro != null || cruza) {
                inicio = i + 1;
                cierre = Optional.ofNullable(registro);
            }
        }
        return medidas;
    }
}
