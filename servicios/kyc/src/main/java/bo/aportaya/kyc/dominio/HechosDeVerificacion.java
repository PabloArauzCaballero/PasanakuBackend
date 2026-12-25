package bo.aportaya.kyc.dominio;

import java.util.UUID;

/**
 * R-UIF-09 (H4.S3.M4) · lo minimo de una verificacion para que otro servicio decida si la acepta: de quien es, en que
 * estado esta y que nivel pidio. Sin documento ni datos de la persona.
 */
public record HechosDeVerificacion(UUID usuarioId, String estado, String nivel) {

    public static final String APROBADA = "APROBADA";

    public boolean aprobada() {
        return APROBADA.equals(estado);
    }

    public boolean de(UUID persona) {
        return usuarioId != null && usuarioId.equals(persona);
    }
}
