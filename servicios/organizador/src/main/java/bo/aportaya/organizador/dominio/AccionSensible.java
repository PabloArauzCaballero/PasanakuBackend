package bo.aportaya.organizador.dominio;

import java.util.Set;

/**
 * Que acciones automatizadas **no** se ejecutan solas.
 *
 * <p>R-ORG-06 (F2.M8, D5; supuesto a confirmar con Pablo): solo la accion que afecta los derechos de una persona
 * exige confirmacion humana — escalar a cobranza, que es el paso hacia la sancion y por eso pasa por expediente
 * (regla 91.4). Entrega, cobro, mora y liquidacion ya NO se confirman a mano: las barreras de dinero (recaudo
 * verificado, cuenta verificada, clave de idempotencia, asiento que cuadra) viven en la operacion, no en un clic.
 */
public final class AccionSensible {

    /**
     * Las que exigen que una persona confirme.
     *
     * <p>Salen de {@code ck_regla_automatizacion_accion}: de las seis admitidas, solo la que desemboca en una sancion.
     */
    public static final Set<String> EXIGEN_CONFIRMACION = Set.of("ESCALAR_COBRANZA");

    /** Las que corren solas: avisan, o mueven dinero con las barreras de la operacion (no con un clic de una persona). */
    public static final Set<String> AUTOMATICAS =
            Set.of("ENVIAR_RECORDATORIO", "GENERAR_COBROS", "EJECUTAR_ENTREGA", "APLICAR_MORA", "LIQUIDAR_PERIODO");

    private AccionSensible() {}

    public static boolean exigeConfirmacion(String accion) {
        return EXIGEN_CONFIRMACION.contains(accion);
    }

    /**
     * Si la accion es sensible, la regla **tiene** que pedir confirmacion.
     *
     * <p>Que la bandera exista no alcanza: una regla marcada como automatica sobre una
     * accion sensible es exactamente el agujero que R-ORG-06 cierra.
     */
    public static boolean esCoherente(String accion, boolean requiereConfirmacionHumana) {
        return !exigeConfirmacion(accion) || requiereConfirmacionHumana;
    }
}
