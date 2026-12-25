package bo.aportaya.nucleofinanciero.dominio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

/**
 * El codigo que lleva impreso un extracto. Es azar (100 bits) y no sale de los datos: nadie lo calcula conociendo la cuenta.
 * En la base queda solo su {@link #huella()}; con ese largo no hace falta pimienta, porque no hay lista que probar.
 */
public record CodigoDeComprobacion(String valor) {

    private static final char SIGNO_MENOS = '\u2212';

    /** Base 32 de Crockford: sin I, L, O ni U, que se confunden al copiarlas de un papel. */
    private static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    private static final int LARGO = 20;
    private static final int GRUPO = 5;

    public static CodigoDeComprobacion nuevo(SecureRandom azar) {
        var codigo = new StringBuilder(LARGO);
        for (int i = 0; i < LARGO; i++) {
            codigo.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
        }
        return new CodigoDeComprobacion(codigo.toString());
    }

    /** Lo que alguien tecleo: sin importar guiones, espacios, mayusculas ni las letras que se confunden. */
    public static Optional<CodigoDeComprobacion> leido(String texto) {
        var limpio = new StringBuilder(LARGO);
        for (char c : texto.toUpperCase(Locale.ROOT).toCharArray()) {
            char igual =
                    switch (c) {
                        case 'O' -> '0';
                        case 'I', 'L' -> '1';
                        default -> c;
                    };
            if (ALFABETO.indexOf(igual) >= 0) {
                limpio.append(igual);
            } else if (!esSeparador(c)) {
                return Optional.empty();
            }
        }
        return limpio.length() == LARGO ? Optional.of(new CodigoDeComprobacion(limpio.toString())) : Optional.empty();
    }

    /** Guiones y espacios de cualquier clase: al copiar de un PDF o de un chat, el guion comun suele volver largo. */
    private static boolean esSeparador(char c) {
        return switch (Character.getType(c)) {
            case Character.DASH_PUNCTUATION, Character.FORMAT, Character.SPACE_SEPARATOR -> true;
            default -> Character.isWhitespace(c) || c == SIGNO_MENOS;
        };
    }

    /** Como va impreso: XXXXX-XXXXX-XXXXX-XXXXX. */
    public String impreso() {
        return String.join(
                "-",
                valor.substring(0, GRUPO),
                valor.substring(GRUPO, 2 * GRUPO),
                valor.substring(2 * GRUPO, 3 * GRUPO),
                valor.substring(3 * GRUPO));
    }

    public String huella() {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(valor.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException imposible) {
            throw new IllegalStateException("Toda JVM trae SHA-256", imposible);
        }
    }

    /** El codigo no se escribe en un log por descuido (regla 90.2.9). */
    @Override
    public String toString() {
        return "CodigoDeComprobacion[***]";
    }
}
