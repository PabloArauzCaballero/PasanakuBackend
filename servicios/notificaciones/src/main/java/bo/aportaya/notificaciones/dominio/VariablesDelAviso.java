package bo.aportaya.notificaciones.dominio;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Las variables con que se renderiza cada plantilla del ciclo, armadas SOLO con lo que trae el evento. Puro.
 *
 * <p><b>D-1 (resuelta con B-58, pacto v2):</b> las plantillas aprobadas piden el nombre del grupo y el numero de
 * periodo. Notificaciones no puede leer la base de grupos ni de aportes (invariante 11) y no inventa: los recibe en el
 * evento ({@code grupoNombre}, {@code periodoNumero}). Si el evento no los trae, NO se arma el aviso (antes se
 * renderizaba «(sin dato)»): quien decide no avisar es {@code AvisosDelCiclo}. Lo que se usa: el importe CON su moneda
 * (regla 91.1.2), el grupo y el periodo tal como los informo grupos, y el pago como comprobante.
 */
public final class VariablesDelAviso {

    private VariablesDelAviso() {}

    /** {@code APORTE_ACREDITADO_*}: {@code monto, grupo, periodo, comprobante}. */
    public static Map<String, String> aporteAcreditado(
            BigDecimal monto, String moneda, String grupoNombre, int periodoNumero, UUID pagoId) {
        return Map.of(
                "monto",
                monto.toPlainString() + " " + moneda,
                "grupo",
                grupoNombre,
                "periodo",
                Integer.toString(periodoNumero),
                "comprobante",
                pagoId.toString());
    }
}
