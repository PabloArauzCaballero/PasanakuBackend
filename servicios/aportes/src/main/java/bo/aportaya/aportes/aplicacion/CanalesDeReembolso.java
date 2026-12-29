package bo.aportaya.aportes.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-19 · de que pagos se admite un reembolso, segun por donde entraron: los de la billetera, que vuelven a ella. Encender los
 * otros suma solo los que nucleo-financiero sabe devolver (QR): de los demas el aviso se descartaria sin mover plata.
 */
@Component
public class CanalesDeReembolso {

    private static final String BILLETERA = "BILLETERA_MOVIL";
    private static final String QR = "QR_INTEROPERABLE";

    private final boolean otrosHabilitados;

    public CanalesDeReembolso(@Value("${aportaya.reembolso.otros-canales.habilitado}") boolean otrosHabilitados) {
        this.otrosHabilitados = otrosHabilitados;
    }

    public boolean admite(String canal) {
        return BILLETERA.equals(canal) || otrosHabilitados && QR.equals(canal);
    }

    /** AP-CU19-20. */
    void exigir(String canal) {
        if (!admite(canal)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(19, 20),
                    "Este pago no salio de la billetera y todavia no se puede reembolsar desde aca. La cuota sigue pagada."
                            + " Escribi a Soporte para que lo resuelvan con vos.");
        }
    }
}
