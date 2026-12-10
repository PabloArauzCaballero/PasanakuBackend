package bo.aportaya.garantia.dominio;

import java.math.BigDecimal;
import java.util.Map;

/**
 * H3.S7.M2 · El beneficio concreto de cada nivel de puntualidad: el porcentaje de aporte al fondo de garantia.
 *
 * <p>Los nombres de los niveles y sus porcentajes son <b>parametros</b> (registro central, F3.S8.M2): esta clase solo
 * resuelve «dado este nivel y esta tabla, cuanto». Un nivel que la tabla no define no tiene porcentaje por omision: se
 * rechaza nombrandolo, porque inventar un porcentaje es decidir plata de alguien (regla 97.5.4).
 */
public final class BeneficioPorNivel {

    private BeneficioPorNivel() {}

    /** El nivel no figura en la tabla de parametros: falta cargarlo, no hay valor por defecto. */
    public static final class NivelSinPorcentaje extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        public NivelSinPorcentaje(String nivel, Iterable<String> conocidos) {
            super("No hay porcentaje de aporte al fondo cargado para el nivel «" + nivel + "» (niveles con valor: "
                    + String.join(", ", conocidos) + "). Cargalo en los parametros financieros.");
        }
    }

    public static BigDecimal porcentajeDelFondo(Map<String, BigDecimal> tabla, String nivel) {
        BigDecimal valor = tabla.get(nivel);
        if (valor == null) {
            throw new NivelSinPorcentaje(nivel, tabla.keySet().stream().sorted().toList());
        }
        return valor;
    }
}
