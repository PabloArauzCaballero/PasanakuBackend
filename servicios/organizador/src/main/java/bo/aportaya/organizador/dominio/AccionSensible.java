package bo.aportaya.organizador.dominio;

import java.util.Set;

/**
 * Que acciones automatizadas **no** se ejecutan solas.
 *
 * <p>R-ORG-06 queda solo donde hay debido proceso (regla 91.4): aplicar la mora y escalar a cobranza castigan a una
 * persona, asi que esperan a que alguien confirme. H2.S1.M8 (supuesto a confirmar con Pablo) retira la confirmacion
 * humana de la entrega y del cobro: esta tarea solo REGISTRA que paso (la accion la ejecuta el servicio dueno del
 * efecto) y ese efecto ya no depende de una persona: la entrega la hace {@code entregas} por sistema, con el recaudo
 * vuelto a preguntar, la cuenta verificada y una sola orden viva (H3.S2.M1), y el cobro es el QR con su webhook firmado
 * (H3.S1). No hay cobertura que confirmar: la empresa no cubre nada (R-NUEVA-2).
 */
public final class AccionSensible {

    /**
     * Las que exigen que una persona confirme: las que castigan a alguien.
     *
     * <p>Salen de {@code ck_regla_automatizacion_accion}: de las seis admitidas, estas dos son sancion.
     */
    public static final Set<String> EXIGEN_CONFIRMACION = Set.of("APLICAR_MORA", "ESCALAR_COBRANZA");

    /** Las que pueden correr solas: avisan, cobran por el QR o dejan correr la entrega automatica. */
    public static final Set<String> AUTOMATICAS =
            Set.of("ENVIAR_RECORDATORIO", "GENERAR_COBROS", "LIQUIDAR_PERIODO", "EJECUTAR_ENTREGA");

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
