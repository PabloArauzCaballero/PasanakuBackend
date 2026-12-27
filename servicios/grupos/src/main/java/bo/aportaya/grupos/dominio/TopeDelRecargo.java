package bo.aportaya.grupos.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/**
 * El tope del recargo por mora que fija cada grupo al crearse (decision del dueño 2026-12-27, R-GRP-24): en la moneda del
 * grupo, mayor que cero y nunca mas del maximo, que viene de configuracion y
 * la base sostiene. Sin tope propio rige el de la
 * politica general, y en los dos casos el recargo tampoco pasa de la cuota (R-GRP-22).
 */
public final class TopeDelRecargo {

    private TopeDelRecargo() {}

    public static void exigirValido(Optional<Dinero> tope, Dinero montoDelAporte, BigDecimal maximo) {
        if (tope.isEmpty()) return;
        Dinero t = tope.get();
        if (t.moneda() != montoDelAporte.moneda()
                || t.monto().signum() <= 0
                || t.monto().compareTo(maximo) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(20, 11),
                    "El tope del recargo por mora va en la moneda del grupo, es mayor que cero y no pasa de "
                            + maximo.stripTrailingZeros().toPlainString() + ".",
                    Map.of(
                            "maximo",
                            maximo.toPlainString(),
                            "moneda",
                            montoDelAporte.moneda().name()));
        }
    }
}
