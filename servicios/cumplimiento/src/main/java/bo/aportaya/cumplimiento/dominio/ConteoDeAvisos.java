package bo.aportaya.cumplimiento.dominio;

/**
 * CU-55 · a cuantas personas afectadas les llego el aviso. «Notificado» sale de aca y no de una marca que pone alguien.
 *
 * @param declarados cuantas personas se dijo que afecto: la ultima estimacion.
 * @param afectados las de listas confirmadas; {@code porConfirmar} todavia no cuentan ni recibieron nada.
 * @param porOtroMedio sin constancia automatica, y una persona registro que les aviso. Se cuenta aparte.
 * @param sinEntregar las que pasaron el tiempo de espera sin constancia. Si la constancia llega despues, dejan de estarlo.
 */
public record ConteoDeAvisos(
        int declarados, int afectados, int avisados, int porOtroMedio, int sinEntregar, int porConfirmar) {

    public int enCamino() {
        return afectados - avisados - porOtroMedio - sinEntregar;
    }

    public int conAviso() {
        return avisados + porOtroMedio;
    }

    /** El sistema les aviso a todos, no hay una lista esperando y son los que se declararon: se cierra solo. */
    public boolean completo() {
        return afectados > 0 && avisados == afectados && porConfirmar == 0 && declarados == afectados;
    }

    /** Lo pueden cerrar dos personas con los numeros a la vista: ni sin nadie avisado, ni con avisos o listas pendientes. */
    public boolean sePuedePedirElCierre() {
        return conAviso() > 0 && enCamino() == 0 && porConfirmar == 0 && !completo();
    }

    public Situacion situacion(boolean datosPersonales, boolean marcadoNotificado) {
        if (!datosPersonales) {
            return Situacion.NO_CORRESPONDE;
        }
        if (afectados == 0) {
            if (marcadoNotificado) {
                return Situacion.SIN_CONSTANCIA;
            }
            return porConfirmar > 0 ? Situacion.POR_CONFIRMAR : Situacion.SIN_LISTA;
        }
        if (enCamino() > 0) {
            return Situacion.AVISANDO;
        }
        if (sinEntregar > 0) {
            return Situacion.CON_FALLIDOS;
        }
        if (porConfirmar > 0) {
            return Situacion.POR_CONFIRMAR;
        }
        return declarados == afectados ? Situacion.AVISADO : Situacion.NUMEROS_DISTINTOS;
    }

    public enum Situacion {
        NO_CORRESPONDE,
        SIN_LISTA,
        POR_CONFIRMAR,
        AVISANDO,
        AVISADO,
        CON_FALLIDOS,
        /** A todos los de las listas les llego, pero no son tantos como los declarados. */
        NUMEROS_DISTINTOS,
        /** Se marco notificado antes de que existieran las listas: no se sabe a quien se aviso. */
        SIN_CONSTANCIA
    }
}
