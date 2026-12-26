package bo.aportaya.kyc.dominio;

/** Para que se abre una foto del expediente. Lista cerrada: viaja en la direccion y no puede llevar datos de nadie. */
public enum MotivoDeLectura {
    REVISION_DEL_ALTA,
    RECLAMO_DEL_TITULAR,
    PEDIDO_DE_AUTORIDAD,
    REVISION_DE_CUMPLIMIENTO;

    /** Revisar el alta solo explica abrir un expediente que todavia espera decision. */
    public boolean correspondeA(ExpedienteDeIdentidad expediente) {
        return this != REVISION_DEL_ALTA || expediente.esperaDecision();
    }
}
