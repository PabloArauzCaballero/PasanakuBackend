package bo.aportaya.publicidad.socios.dominio;

import java.util.List;
import java.util.Optional;

/** El primer paso pendiente del alta (E7): donde retoma el asistente quien vuelve otro dia u otra persona. */
public final class PasoDelAlta {

    private PasoDelAlta() {}

    public static String de(String estado, List<String> faltantes, Optional<PaqueteDeSocio.Vigente> paquete) {
        if ("RECHAZADO".equals(estado)) {
            return "RECHAZADO";
        }
        if ("APROBADO".equals(estado)) {
            return paquete.map(p -> p.usuarios() == 0 ? "ACCESOS" : "LISTO").orElse("PAQUETE");
        }
        if (faltantes.stream().anyMatch(f -> f.startsWith("DOCUMENTO_"))) {
            return "DOCUMENTOS";
        }
        if (faltantes.contains("REPRESENTANTE_LEGAL")
                || faltantes.contains("KYC_REPRESENTANTE")
                || faltantes.contains("BENEFICIARIOS_FINALES")) {
            return "PERSONAS";
        }
        return faltantes.isEmpty() ? "DECISION" : "CUENTA"; // lo que queda es la cuenta o algun cribado
    }
}
