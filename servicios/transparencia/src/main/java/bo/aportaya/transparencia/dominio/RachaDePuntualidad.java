package bo.aportaya.transparencia.dominio;

import java.util.List;

/**
 * H3.S7.M3 · La racha de aportes puntuales, calculada solo con hechos y con debido proceso (regla 91.4).
 *
 * <p>Un atraso <b>no corta la racha</b> hasta que el expediente queda firme: mientras esta en descargo o apelacion la
 * racha se congela (ni suma ni se pierde). Si el expediente se resuelve a favor de la persona (descargo aceptado,
 * apelacion aceptada o anulado por error) el periodo cuenta como puntual: la racha es <i>recuperable por debido
 * proceso</i>. Solo un atraso FIRME la corta.
 *
 * <p>Funcion pura y determinista: los mismos periodos, la misma racha.
 */
public final class RachaDePuntualidad {

    public enum Periodo {
        /** Pagado en fecha o antes, confirmado. */
        PUNTUAL,
        /** Atraso con expediente todavia en descargo o apelacion. */
        ATRASO_EN_PROCESO,
        /** Atraso cuyo expediente se resolvio a favor de la persona. */
        ATRASO_RECUPERADO,
        /** Atraso con expediente firme. */
        ATRASO_FIRME
    }

    /** @param actual los periodos seguidos que cuentan, contados hacia atras desde el ultimo */
    public record Racha(int actual, int mejor, boolean congelada) {}

    private RachaDePuntualidad() {}

    /** {@code periodos} en orden cronologico, el ultimo es el mas reciente. */
    public static Racha de(List<Periodo> periodos) {
        int corrida = 0;
        int mejor = 0;
        for (Periodo p : periodos) {
            switch (p) {
                case PUNTUAL, ATRASO_RECUPERADO -> {
                    corrida++;
                    mejor = Math.max(mejor, corrida);
                }
                case ATRASO_FIRME -> corrida = 0;
                case ATRASO_EN_PROCESO -> {
                    // ni suma ni corta: se resuelve primero el expediente
                }
            }
        }
        boolean congelada = periodos.stream().anyMatch(p -> p == Periodo.ATRASO_EN_PROCESO);
        return new Racha(corrida, mejor, congelada);
    }
}
