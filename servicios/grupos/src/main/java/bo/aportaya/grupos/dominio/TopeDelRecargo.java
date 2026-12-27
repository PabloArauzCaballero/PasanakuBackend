package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * El tope del recargo por mora que fija cada grupo al crearse (decision del dueño 2026-12-27, R-GRP-24): en la moneda del
 * grupo, mayor que cero y nunca mas de {@link #MAXIMO}. La base sostiene el mismo maximo. Sin tope propio rige el de la
 * politica general, y en los dos casos el recargo tampoco pasa de la cuota (R-GRP-22).
 */
public final class TopeDelRecargo {

    /** El maximo, en la moneda del grupo. */
    public static final BigDecimal MAXIMO = new BigDecimal("100.00");

    private TopeDelRecargo() {}

    public static void exigirValido(Optional<Dinero> tope, Dinero montoDelAporte) {
        if (tope.isEmpty()) return;
        Dinero t = tope.get();
        if (t.moneda() != montoDelAporte.moneda()
                || t.monto().signum() <= 0
                || t.monto().compareTo(MAXIMO) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(20, 11),
                    "El tope del recargo por mora va en la moneda del grupo, es mayor que cero y no pasa de 100.",
                    Map.of(
                            "maximo",
                            MAXIMO.toPlainString(),
                            "moneda",
                            montoDelAporte.moneda().name()));
        }
    }
}
