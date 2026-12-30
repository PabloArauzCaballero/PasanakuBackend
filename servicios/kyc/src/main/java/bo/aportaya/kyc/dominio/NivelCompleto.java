package bo.aportaya.kyc.dominio;

import java.util.List;
import java.util.UUID;

/** Donde esta el pedido de una persona para subir al nivel mas alto (AVANZADO en kyc, COMPLETO en la cuenta). */
public record NivelCompleto(Situacion situacion, UUID verificacionId, String motivoRechazo, List<String> fotos) {

    public enum Situacion {
        NO_DISPONIBLE,
        REQUIERE_VERIFICACION,
        DISPONIBLE,
        EN_REVISION,
        APROBADA,
        RECHAZADA
    }

    public static NivelCompleto sinPedido(Situacion situacion) {
        return new NivelCompleto(situacion, null, null, List.of());
    }
}
