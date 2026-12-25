package bo.aportaya.entregas.dominio;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * F3.S2.M2 · la firma del aviso del proveedor de desembolso: HMAC-SHA256 sobre {@code timestamp + "." + cuerpoCrudo}
 * y una ventana de +-5 minutos sobre ESE timestamp firmado. Es el mismo esquema del webhook de la pasarela de cobro
 * (regla 91.3.2): la firma se valida siempre, tambien en desarrollo. Puro y sin estado, comparacion en tiempo
 * constante (CWE-208).
 */
public final class FirmaDelAvisoDeDesembolso {

    public static final Duration VENTANA = Duration.ofMinutes(5);

    private static final String ALGORITMO = "HmacSHA256";

    private FirmaDelAvisoDeDesembolso() {}

    public static String firmar(String timestamp, String cuerpoCrudo, String secreto) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), ALGORITMO));
            byte[] firma = mac.doFinal((timestamp + "." + cuerpoCrudo).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(firma);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular HmacSHA256", e);
        }
    }

    public static boolean firmaValida(String timestamp, String cuerpoCrudo, String firmaRecibida, String secreto) {
        if (firmaRecibida == null
                || firmaRecibida.isBlank()
                || timestamp == null
                || timestamp.isBlank()
                || cuerpoCrudo == null
                || secreto == null
                || secreto.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                firmar(timestamp, cuerpoCrudo, secreto).getBytes(StandardCharsets.UTF_8),
                firmaRecibida.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    /** El borde es inclusivo: un aviso a exactamente +-5 minutos se acepta. */
    public static boolean dentroDeVentana(long timestampEpochSegundos, Instant ahora) {
        return Duration.between(Instant.ofEpochSecond(timestampEpochSegundos), ahora)
                        .abs()
                        .compareTo(VENTANA)
                <= 0;
    }
}
