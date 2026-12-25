package bo.aportaya.publicidad.dominio;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * CU-167 · el codigo de un solo uso con el que quien compro autoriza la entrega. Ocho digitos de un generador
 * criptografico; de lo que se guarda no se puede volver al codigo sin el secreto del servicio (HMAC-SHA-256, regla
 * 90.2.9, NIST SP 800-63B-4 §3.1.3). La huella incluye la compra: el mismo numero no sirve en otra.
 */
public final class CodigoSecreto {

    /** Menos que esto no protege ocho digitos de una busqueda fuera de linea. */
    public static final int LARGO_MINIMO_DEL_SECRETO = 32;

    private static final String QR = "APORTAYA:ENTREGA:1:";
    private static final Pattern DIGITOS = Pattern.compile("^\\d{8}$");
    private static final Pattern TEXTO_DEL_QR =
            Pattern.compile("^" + QR + "([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}):(\\d{8})$");
    private static final SecureRandom AZAR = new SecureRandom();

    private final byte[] secreto;

    public CodigoSecreto(String secreto) {
        if (secreto == null || secreto.length() < LARGO_MINIMO_DEL_SECRETO) {
            throw new IllegalArgumentException("el secreto de los codigos de entrega necesita al menos "
                    + LARGO_MINIMO_DEL_SECRETO + " caracteres");
        }
        this.secreto = secreto.getBytes(StandardCharsets.UTF_8);
    }

    public static String nuevo() {
        return String.format("%08d", AZAR.nextInt(100_000_000));
    }

    public static String contenidoQr(UUID compraId, String codigo) {
        return QR + compraId + ":" + codigo;
    }

    /**
     * Los ocho digitos de lo que se escribio o se escaneo. Vacio si no tiene esa forma o si el QR es de otra compra: para
     * quien verifica es lo mismo que un codigo incorrecto.
     */
    public static Optional<String> leer(String entrada, UUID compraId) {
        if (entrada == null) {
            return Optional.empty();
        }
        String limpia = entrada.replaceAll("\\s", "");
        if (DIGITOS.matcher(limpia).matches()) {
            return Optional.of(limpia);
        }
        Matcher qr = TEXTO_DEL_QR.matcher(limpia);
        return qr.matches() && qr.group(1).equals(compraId.toString()) ? Optional.of(qr.group(2)) : Optional.empty();
    }

    public String huella(UUID compraId, String codigo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((compraId + ":" + codigo).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 es obligatorio en toda JVM", e);
        }
    }

    /** Compara en tiempo constante. */
    public boolean coincide(String huellaGuardada, UUID compraId, String codigo) {
        return MessageDigest.isEqual(
                huellaGuardada.getBytes(StandardCharsets.US_ASCII),
                huella(compraId, codigo).getBytes(StandardCharsets.US_ASCII));
    }
}
