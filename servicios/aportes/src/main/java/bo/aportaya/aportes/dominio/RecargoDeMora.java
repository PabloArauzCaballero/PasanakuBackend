package bo.aportaya.aportes.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * CU-21 · Cuanto recargo corresponde por atrasarse. Puro.
 *
 * <p>El recargo tiene **tope**, y no es un detalle: sin el, un atraso largo genera una
 * deuda que crece sola hasta volverse impagable, y una deuda impagable no la cobra
 * nadie — el grupo pierde igual y ademas pierde al participante.
 *
 * <p>Los dias de gracia se cuentan antes: dentro de ellos el recargo es cero. Cobrar
 * desde el primer dia castigaria a quien paga un dia tarde igual que a quien no paga.
 */
public final class RecargoDeMora {

    private RecargoDeMora() {}

    public enum Tipo {
        FIJO,
        PORCENTUAL
    }

    /**
     * D34 · el recargo porcentual es a lo sumo 3 % MENSUAL (Codigo Civil art. 409), no se capitaliza (art. 412: no hay
     * tipo diario ni compuesto) y nunca pasa de la cuota (art. 534). La misma cota la sostiene la base (R-GRP-22).
     */
    public static final BigDecimal TASA_MAXIMA_MENSUAL = new BigDecimal("3.00");

    /**
     * La politica del grupo, tal como la guarda {@code politica_mora}: en los tipos porcentuales {@code valor} es un
     * PORCENTAJE ({@code 2.00} es 2 %), no una fraccion. Leerlo como fraccion cobraba 200 % de la cuota.
     */
    public record Politica(
            int diasGracia,
            Tipo tipo,
            BigDecimal valor,
            Dinero tope,
            int diasParaMoraGrave,
            int diasParaIncumplimiento) {

        /** El porcentaje como factor: {@code 2.00} es {@code 0.0200}. */
        BigDecimal fraccion() {
            return valor.movePointLeft(2);
        }
    }

    public record Calculo(Dinero recargo, int diasDeMora, String severidad) {}

    /**
     * @param diasDeAtraso desde el vencimiento, ya calculados por quien llama
     */
    public static Calculo calcular(Dinero montoOriginal, int diasDeAtraso, Politica politica) {
        if (politica.tipo() == Tipo.PORCENTUAL && politica.valor().compareTo(TASA_MAXIMA_MENSUAL) > 0) {
            throw new bo.aportaya.plataforma.dominio.ErrorDeDominio(
                    "La tasa de recargo no puede pasar de 3 % mensual (D34, art. 409 del Codigo Civil).");
        }
        int mora = Math.max(0, diasDeAtraso - politica.diasGracia());
        if (mora == 0) {
            return new Calculo(Dinero.cero(montoOriginal.moneda()), 0, "AL_DIA");
        }

        Dinero bruto =
                switch (politica.tipo()) {
                    case FIJO -> Dinero.de(politica.valor(), montoOriginal.moneda());
                    case PORCENTUAL -> montoOriginal.por(politica.fraccion(), RoundingMode.HALF_UP);
                };

        // El tope manda siempre: una deuda que crece sola hasta ser impagable no la
        // cobra nadie.
        Dinero recargo = bruto.esMayorQue(politica.tope()) ? politica.tope() : bruto;
        // D34 · y nunca mas que la cuota (art. 534: la pena no supera la obligacion).
        if (recargo.esMayorQue(montoOriginal)) {
            recargo = montoOriginal;
        }
        return new Calculo(recargo, mora, severidad(mora, politica));
    }

    private static String severidad(int diasDeMora, Politica politica) {
        if (diasDeMora >= politica.diasParaIncumplimiento()) {
            return "INCUMPLIMIENTO";
        }
        return diasDeMora >= politica.diasParaMoraGrave() ? "MORA_GRAVE" : "MORA";
    }
}
