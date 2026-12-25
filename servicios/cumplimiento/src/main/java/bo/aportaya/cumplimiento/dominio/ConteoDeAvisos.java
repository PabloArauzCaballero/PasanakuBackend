package bo.aportaya.cumplimiento.dominio;

/**
 * CU-55 · a cuantas personas afectadas les llego el aviso. «Notificado» sale de aca y no de una marca que pone alguien.
 *
 * @param afectados las de listas confirmadas; {@code porConfirmar} todavia no cuentan ni recibieron nada.
 * @param porOtroMedio sin constancia automatica, y una persona registro que les aviso. Se cuenta aparte.
 * @param sinEntregar las que pasaron el tiempo de espera sin constancia. Si la constancia llega despues, dejan de estarlo.
 */
public record ConteoDeAvisos(int afectados, int avisados, int porOtroMedio, int sinEntregar, int porConfirmar) {

    public int enCamino() {
        return afectados - avisados - porOtroMedio - sinEntregar;
    }

    public boolean leLlegoATodos() {
        return afectados > 0 && avisados + porOtroMedio == afectados;
    }

    /** Una persona puede cerrarlo con fallidos a la vista, pero no sin nadie avisado ni con avisos todavia en camino. */
    public boolean sePuedeCerrar() {
        return avisados + porOtroMedio > 0 && enCamino() == 0;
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
        return sinEntregar > 0 ? Situacion.CON_FALLIDOS : Situacion.AVISADO;
    }

    public enum Situacion {
        NO_CORRESPONDE,
        SIN_LISTA,
        POR_CONFIRMAR,
        AVISANDO,
        AVISADO,
        CON_FALLIDOS,
        /** Se marco notificado antes de que existieran las listas: no se sabe a quien se aviso. */
        SIN_CONSTANCIA
    }
}
