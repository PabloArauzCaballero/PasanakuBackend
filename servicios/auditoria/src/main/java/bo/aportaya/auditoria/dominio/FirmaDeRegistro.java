package bo.aportaya.auditoria.dominio;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Verifies the HMAC-SHA256 signature of a platform record (deployment or backup) sent by the host scripts. Pure.
 *
 * <p>Coolify does not sign its webhook notifications (its docs say so), so the receiver is generic: whoever calls it
 * signs the exact bytes of {@code cargaUtil} with a shared secret. Comparison is constant-time, an empty secret denies
 * everything (fail closed), and {@code emitidoEn} must fall inside {@link #VENTANA} to bound replays of a captured
 * request; the unique {@code clave_evento} makes a replay inside the window a no-op anyway.
 */
public final class FirmaDeRegistro {

    /** How far {@code emitidoEn} may be from the server clock, in either direction. */
    public static final Duration VENTANA = Duration.ofMinutes(10);

    private static final String ALGORITMO = "HmacSHA256";

    private FirmaDeRegistro() {}

    /** Lowercase hex HMAC-SHA256 of {@code cargaUtil}; the host script computes the same with openssl. */
    public static String firmar(String cargaUtil, String secreto) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), ALGORITMO));
            byte[] bytes = mac.doFinal(cargaUtil.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo firmar la carga util", e);
        }
    }

    /** True only with a configured secret and a matching signature. */
    public static boolean firmaValida(String cargaUtil, String firma, String secreto) {
        if (cargaUtil == null || firma == null || secreto == null || secreto.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                firmar(cargaUtil, secreto).getBytes(StandardCharsets.UTF_8), firma.getBytes(StandardCharsets.UTF_8));
    }

    /** True if {@code emitidoEn} is within {@link #VENTANA} of {@code ahora}. */
    public static boolean dentroDeLaVentana(Instant emitidoEn, Instant ahora) {
        return emitidoEn != null && Duration.between(emitidoEn, ahora).abs().compareTo(VENTANA) <= 0;
    }
}
