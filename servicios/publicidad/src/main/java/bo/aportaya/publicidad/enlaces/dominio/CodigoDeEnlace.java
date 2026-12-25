package bo.aportaya.publicidad.enlaces.dominio;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * El codigo de un enlace: diez caracteres al azar de un alfabeto de 57 (unos 58 bits), sin los que se confunden al
 * copiarlos de un papel (0/O, 1/I/l). Al azar y no correlativo: con un contador, quien tiene un enlace tiene todos
 * (R-ENL-01).
 */
public final class CodigoDeEnlace {

    private static final String ALFABETO = "23456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz";
    private static final int LARGO = 10;
    private static final Pattern FORMA = Pattern.compile("[2-9A-HJ-NP-Za-km-z]{" + LARGO + "}");
    private static final SecureRandom AZAR = new SecureRandom();

    private CodigoDeEnlace() {}

    public static String nuevo() {
        StringBuilder codigo = new StringBuilder(LARGO);
        for (int i = 0; i < LARGO; i++) {
            codigo.append(ALFABETO.charAt(AZAR.nextInt(ALFABETO.length())));
        }
        return codigo.toString();
    }

    /** Lo que no tiene la forma ni siquiera se busca en la base. */
    public static boolean tieneForma(String texto) {
        return texto != null && FORMA.matcher(texto).matches();
    }
}
