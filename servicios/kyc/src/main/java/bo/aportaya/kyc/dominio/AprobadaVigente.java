package bo.aportaya.kyc.dominio;

import java.util.UUID;

/** Una persona con la identidad aprobada y vigente hoy, con quien la aprobo. Sin datos de personas. */
public record AprobadaVigente(UUID usuarioId, UUID verificacionId, String nivelSolicitado, UUID revisadaPor) {

    /** El nivel que la verificacion otorga (AMB-F7): AVANZADO se publica como COMPLETO, el valor de la cuenta. */
    public String nivelOtorgado() {
        return nivelOtorgado(nivelSolicitado);
    }

    public static String nivelOtorgado(String nivelSolicitado) {
        return "AVANZADO".equals(nivelSolicitado) ? "COMPLETO" : nivelSolicitado;
    }
}
