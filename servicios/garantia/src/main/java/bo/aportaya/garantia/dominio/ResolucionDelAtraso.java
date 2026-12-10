package bo.aportaya.garantia.dominio;

import java.time.Duration;
import java.time.OffsetDateTime;

/**
 * H3.S7.M3 · en que quedo el atraso de un aporte, para «Grupo perfecto» de {@code transparencia}. No decide nada nuevo:
 * lo DEDUCE de {@link Firmeza} (la misma regla que dice cuando se puede sancionar, regla 91.4) y solo separa, dentro del
 * expediente terminado, el que se cerro <b>a favor de la persona</b> del que se cerro con el atraso a cuestas.
 *
 * <p>Supuesto A1 (a confirmar con Pablo): un expediente {@code SUBSANADO} (la persona pago tarde), {@code CASTIGADO} o
 * {@code PRESCRITO} NO es a favor de la persona: el atraso existio, asi que el grupo no fue perfecto. Solo se cuenta a
 * favor lo {@code ANULADO_POR_ERROR}, el descargo {@code ACEPTADO} y la apelacion {@code ACEPTADA}.
 */
public enum ResolucionDelAtraso {
    EN_PROCESO,
    FIRME,
    A_FAVOR_DE_LA_PERSONA,
    CERRADO_CON_ATRASO;

    public static ResolucionDelAtraso de(Firmeza.Hechos h, Duration plazoDeApelacion, OffsetDateTime ahora) {
        return switch (Firmeza.de(h, plazoDeApelacion, ahora)) {
            case EN_PLAZO_DE_DESCARGO, DESCARGO_SIN_RESOLVER, EN_PLAZO_DE_APELACION, EN_APELACION -> EN_PROCESO;
            case FIRME -> FIRME;
            case TERMINADO ->
                EstadoDelExpediente.ANULADO_POR_ERROR.equals(h.estadoCorriente())
                                || "ACEPTADO".equals(h.estadoDelDescargo())
                                || "ACEPTADA".equals(h.estadoDeLaApelacion())
                        ? A_FAVOR_DE_LA_PERSONA
                        : CERRADO_CON_ATRASO;
        };
    }
}
