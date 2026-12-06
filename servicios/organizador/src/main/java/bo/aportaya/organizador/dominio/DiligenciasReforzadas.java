package bo.aportaya.organizador.dominio;

import java.util.UUID;

/**
 * R-UIF-09 (H4.S3.M4, decision de Pablo 2026-12-04) · si la verificacion que presenta quien postula (CU-90) existe, esta
 * aprobada y es suya. La contesta {@code kyc} por su contrato ({@code comprobarDiligenciaReforzada},
 * {@code contratos/pactos/organizador-kyc-diligencia-reforzada.json}); desde el corte la FK hacia su tabla no existe
 * (regla 98.1.1).
 *
 * <p><b>Regla del consumidor:</b> si kyc no contesta algo entendible, la implementacion lanza el error del contrato
 * ({@code AP-CU90-07}) y no devuelve una comprobacion. "No se pudo saber" jamas se lee como "esta aprobada".
 */
public interface DiligenciasReforzadas {

    /** Lo que contesto kyc. Si no existe, los demas son false y no hay nivel. */
    record Comprobacion(boolean existe, boolean aprobada, boolean delTitular, String nivel) {

        /** Sirve para postular: existe, esta aprobada y es de quien la presenta. */
        public boolean sirve() {
            return existe && aprobada && delTitular;
        }
    }

    Comprobacion comprobar(UUID verificacionId, UUID usuarioId);
}
