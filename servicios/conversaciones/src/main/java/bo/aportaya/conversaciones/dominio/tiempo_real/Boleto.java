package bo.aportaya.conversaciones.dominio.tiempo_real;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;

/**
 * El boleto que autentica el WebSocket (CU-153, ADR-071 §3): 256 bits de {@link SecureRandom} en base64url sin
 * relleno (43 caracteres). La base guarda solo su SHA-256 en hexadecimal ({@code boleto_tiempo_real.hash_boleto}): con
 * la base en la mano no se arma un boleto valido.
 *
 * <p>{@link #toString()} no muestra el valor: un boleto en un log es un boleto que alguien puede usar durante 60 s.
 */
public record Boleto(String valor, String hash) {

    private static final int BYTES = 32;
    private static final SecureRandom AZAR = new SecureRandom();

    public Boleto {
        Objects.requireNonNull(valor, "valor");
        Objects.requireNonNull(hash, "hash");
    }

    public static Boleto nuevo() {
        byte[] crudo = new byte[BYTES];
        AZAR.nextBytes(crudo);
        String valor = Base64.getUrlEncoder().withoutPadding().encodeToString(crudo);
        return new Boleto(valor, hashDe(valor));
    }

    /** El SHA-256 del boleto tal como llego en el marco {@code autenticar}. */
    public static String hashDe(String valor) {
        try {
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumen);
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("La JVM no trae SHA-256", imposible);
        }
    }

    /** Forma minima de un boleto: lo demas ni se consulta en la base. */
    public static boolean tieneForma(String valor) {
        return valor != null && valor.length() >= 43 && valor.length() <= 64 && valor.matches("[A-Za-z0-9_-]+");
    }

    @Override
    public String toString() {
        return "Boleto[***]";
    }
}
