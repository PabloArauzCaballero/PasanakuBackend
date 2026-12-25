package bo.aportaya.publicidad.socios.dominio;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Que falta para poder APROBAR un expediente KYB (CU-143, paso 6), con los codigos estables del contrato. Vacio = listo.
 * Los documentos obligatorios son configuracion ({@code aportaya.socios.kyb.documentos-obligatorios}, A2-1): este atomo
 * no decide cuales, solo compara.
 */
public final class FaltantesDelExpediente {

    private FaltantesDelExpediente() {}

    /** Lo que se sabe del expediente al momento de decidir. */
    public record Estado(
            Set<String> documentosVigentes,
            boolean conRepresentante,
            boolean kycAprobado,
            String resultadoCribado,
            String verificacionDeCuenta,
            int beneficiarios,
            boolean beneficiariosCribados) {}

    public static List<String> de(Estado e, List<String> documentosObligatorios) {
        List<String> faltan = new ArrayList<>();
        for (String tipo : documentosObligatorios) {
            if (!e.documentosVigentes().contains(tipo)) {
                faltan.add("DOCUMENTO_" + tipo);
            }
        }
        if (!e.conRepresentante()) {
            faltan.add("REPRESENTANTE_LEGAL");
        }
        if (!e.kycAprobado()) {
            faltan.add("KYC_REPRESENTANTE");
        }
        if (!"SIN_COINCIDENCIA".equals(e.resultadoCribado()) && !"DESCARTADA".equals(e.resultadoCribado())) {
            faltan.add("CRIBADO");
        }
        if (e.beneficiarios() == 0) {
            faltan.add("BENEFICIARIOS_FINALES");
        } else if (!e.beneficiariosCribados()) {
            faltan.add("CRIBADO_BENEFICIARIOS");
        }
        if (!"VERIFICADO".equals(e.verificacionDeCuenta())) {
            faltan.add("CUENTA_BANCARIA_VERIFICADA");
        }
        return List.copyOf(faltan);
    }
}
