package bo.aportaya.notificaciones.dominio;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Las variables con que se renderiza cada plantilla del ciclo, armadas SOLO con lo que trae el evento. Puro.
 *
 * <p><b>Decision D-1 de EJEC-12 (DECISION_REQUIRED):</b> las plantillas aprobadas piden datos que los productores no
 * publican (el nombre del grupo, el numero de periodo). Notificaciones no puede leer la base de grupos ni de aportes
 * (invariante 11) y no inventa: lo que el evento no trae se renderiza como {@link #SIN_DATO}, en este unico lugar, para
 * que el dia que el productor sume el campo se cambie aca y en ningun otro. Lo que si viene se usa tal cual: el importe
 * CON su moneda (regla 91.1.2) y el pago como comprobante.
 */
public final class VariablesDelAviso {

    /** Lo que se muestra en lugar de un dato que el evento no trae. Visible a proposito: no se disimula el hueco. */
    public static final String SIN_DATO = "(sin dato)";

    private VariablesDelAviso() {}

    /** {@code APORTE_ACREDITADO_*}: {@code monto, grupo, periodo, comprobante}. */
    public static Map<String, String> aporteAcreditado(BigDecimal monto, String moneda, UUID pagoId) {
        return Map.of(
                "monto",
                monto.toPlainString() + " " + moneda,
                "grupo",
                SIN_DATO,
                "periodo",
                SIN_DATO,
                "comprobante",
                pagoId.toString());
    }
}
