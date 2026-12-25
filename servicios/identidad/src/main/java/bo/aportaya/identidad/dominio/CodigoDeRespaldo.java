package bo.aportaya.identidad.dominio;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;

/**
 * CU-195 · La forma de un codigo de respaldo: 24 simbolos Crockford Base32 (120 bits), en grupos de cuatro.
 *
 * <p>120 bits y no seis digitos: NIST SP 800-63B-4 exige hash de contrasena con sal por debajo de 112 bits; por encima
 * alcanza un hash aprobado, y ademas no se confunde nunca con un codigo TOTP. El alfabeto no tiene I, L, O ni U: quien lo
 * copia de un papel no duda, y si igual escribe una, se lee como la que quiso.
 */
public final class CodigoDeRespaldo {

    public static final int CANTIDAD = 10;
    static final int LARGO = 24;
    private static final int GRUPO = 4;
    private static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    private CodigoDeRespaldo() {}

    public static String nuevo(SecureRandom azar) {
        StringBuilder codigo = new StringBuilder();
        for (int i = 0; i < LARGO; i++) {
            if (i > 0 && i % GRUPO == 0) {
                codigo.append('-');
            }
            codigo.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
        }
        return codigo.toString();
    }

    /** Sin guiones ni espacios y en mayusculas; vacio si no tiene la forma de un codigo de respaldo. */
    public static Optional<String> normalizar(String presentado) {
        if (presentado == null) {
            return Optional.empty();
        }
        String limpio = presentado
                .replaceAll("[\\s-]", "")
                .toUpperCase(Locale.ROOT)
                .replace('O', '0')
                .replace('I', '1')
                .replace('L', '1');
        boolean valido = limpio.length() == LARGO && limpio.chars().allMatch(c -> ALFABETO.indexOf(c) >= 0);
        return valido ? Optional.of(limpio) : Optional.empty();
    }
}
