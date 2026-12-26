package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo;
import java.util.Arrays;
import java.util.List;

/**
 * CU-13 5a · Que retenciones vuelven solas a la persona cuando vencen. Puro.
 *
 * <p>El {@code switch} no tiene rama por omision a proposito: un motivo nuevo no compila hasta que alguien decida.
 */
public final class LiberacionAlVencer {

    private LiberacionAlVencer() {}

    public static boolean esSola(Motivo motivo) {
        return switch (motivo) {
            // Su operacion se entera por el evento, o ya nadie la puede terminar.
            case COMPRA_A_ALIADO, COMPRA_EN_MERCADO -> true;
            case APORTE_PROGRAMADO, ENTREGA_EN_CURSO, COMISION_PENDIENTE -> true;
            // La orden de inversion puede seguir viva y no escucha el evento: soltarla la dejaria sin con que pagar.
            case INVERSION_VOLUNTARIA -> false;
            // Las decide una persona: quien la ordeno, quien resuelve la disputa o quien mira la alerta.
            case ORDEN_AUTORIDAD, DISPUTA, ANTIFRAUDE -> false;
        };
    }

    public static List<String> motivos() {
        return Arrays.stream(Motivo.values())
                .filter(LiberacionAlVencer::esSola)
                .map(Motivo::name)
                .toList();
    }
}
