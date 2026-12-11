package bo.aportaya.identidad.infraestructura;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Lo que se guarda de un refresh (F1.L4.M15, regla 90.2.9): su HMAC-SHA256 con pepper, no un SHA-256 desnudo que se
 * invierte por diccionario si se filtra la tabla. El SHA-256 solo sirve para reconocer los refrescos emitidos antes del
 * HMAC (expandir antes de contraer, regla 97.3.5): se canjean una vez y el siguiente de la familia ya sale con HMAC.
 */
public final class HuellaDeRefresco {

    private static final String PROPOSITO = "REFRESCO_SESION";

    private final SecretoDeInvitacion pepper;

    public HuellaDeRefresco(SecretoDeInvitacion pepper) {
        this.pepper = pepper;
    }

    public String hmac(String enClaro) {
        return pepper.firmar(PROPOSITO, enClaro);
    }

    /**
     * El SHA-256 en hexadecimal, calculado aca y no con {@code digest()} de pgcrypto: la extension vive en
     * {@code public}, que no esta en el {@code search_path} del rol del servicio ({@code svc_identidad}). Mismo formato
     * que {@code encode(digest(x, 'sha256'), 'hex')}.
     */
    public static String sha256(String enClaro) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(enClaro.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 es obligatorio en toda JVM", e);
        }
    }
}
