package bo.aportaya.garantia.dominio;

import static bo.aportaya.garantia.dominio.AporteAlFondo.CUENTA_POR_COBRAR_AL_MOROSO;
import static bo.aportaya.garantia.dominio.AporteAlFondo.FONDO_DEL_GRUPO;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

/**
 * F3.S3.M4 · el recargo por mora: {@code tasa % de la cuota vencida}, hacia abajo al centavo, con tope. D34 (Pablo,
 * 2026-12-10): se acredita al FONDO DEL GRUPO (el fondo cubrio la cuota y el moroso se la debe): el asiento NUNCA toca una
 * cuenta de la empresa ni de sistema ({@code D CUENTA_POR_COBRAR_AL_MOROSO / H FONDO_DEL_GRUPO}). Cuando el fondo NO
 * alcanzo, el recargo de la cuota sin cubrir lo cobra {@code aportes} y va a quien espero (ver {@code DestinoDelCobro}). Si el descargo prospera se anula con el contra-asiento
 * exacto, no con una edicion del anterior (regla 91.1.3).
 *
 * <p>La tasa y el tope son parametros (D32, provisionales de Pablo); el tope admite {@code MONTO} o
 * {@code PORCENTAJE_DE_LA_CUOTA}, cualquier otra unidad se rechaza en vez de adivinarla (regla 97.5.4).
 */
public record RecargoPorMora(Dinero cuota, Dinero monto, boolean topado) {

    private static final BigDecimal TASA_MAXIMA = new BigDecimal("3");
    private static final BigDecimal CIEN = BigDecimal.ONE.scaleByPowerOfTen(2);

    public static RecargoPorMora calcular(
            Dinero cuotaVencida, BigDecimal tasaPorcentual, String unidadDelTope, BigDecimal valorDelTope) {
        if (cuotaVencida.esNegativo()) {
            throw new ErrorDeDominio("La cuota vencida no puede ser negativa (regla 91.2.2).");
        }
        if (tasaPorcentual == null || tasaPorcentual.signum() < 0) {
            throw new ErrorDeDominio("La tasa de recargo no puede ser negativa.");
        }
        if (valorDelTope == null || valorDelTope.signum() < 0) {
            throw new ErrorDeDominio("El tope del recargo no puede ser negativo.");
        }
        // D34 (arts. 409 y 534 del Codigo Civil): hasta 3 % mensual y nunca mas que la cuota.
        if (tasaPorcentual.compareTo(TASA_MAXIMA) > 0) {
            throw new ErrorDeDominio("La tasa de recargo no puede pasar de 3 % mensual (D34).");
        }
        Dinero tope =
                switch (unidadDelTope) {
                    case "MONTO" -> Dinero.de(valorDelTope, cuotaVencida.moneda());
                    case "PORCENTAJE_DE_LA_CUOTA" -> cuotaVencida.por(valorDelTope.divide(CIEN), RoundingMode.DOWN);
                    default ->
                        throw new ErrorDeDominio(
                                "Unidad de tope no soportada: «" + unidadDelTope + "» (DECISION_REQUIRED, Pablo).");
                };
        Dinero bruto = cuotaVencida.por(tasaPorcentual.divide(CIEN), RoundingMode.DOWN);
        Dinero techo = tope.esMayorQue(cuotaVencida) ? cuotaVencida : tope;
        boolean topado = bruto.esMayorQue(techo);
        return new RecargoPorMora(cuotaVencida, topado ? techo : bruto, topado);
    }

    /** {@code D CUENTA_POR_COBRAR_AL_MOROSO / H FONDO_DEL_GRUPO} (D34); vacio si el recargo es cero. */
    public List<Map<String, Object>> asiento() {
        return Partidas.dos(CUENTA_POR_COBRAR_AL_MOROSO, FONDO_DEL_GRUPO, monto);
    }

    /**
     * Lo que viaja en el evento: origen AJUSTE, identificado por la deuda (el recargo se aplica UNA vez por deuda). Con
     * {@code anulacion} las partidas son el contra-asiento.
     */
    public Map<String, Object> comoCarga(java.util.UUID deudaId, boolean anulacion) {
        return Map.of(
                "origenTipo",
                "AJUSTE",
                "origenId",
                deudaId.toString(),
                "partidas",
                anulacion ? contraAsiento() : asiento());
    }

    /** El contra-asiento: las mismas cuentas al reves, por el mismo importe. */
    public List<Map<String, Object>> contraAsiento() {
        return Partidas.dos(FONDO_DEL_GRUPO, CUENTA_POR_COBRAR_AL_MOROSO, monto);
    }
}
