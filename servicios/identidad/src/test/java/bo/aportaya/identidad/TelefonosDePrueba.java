package bo.aportaya.identidad;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * El telefono de una persona sintetica: distinto en cada llamada, nunca al azar.
 *
 * <p>Las pruebas comparten la base de la corrida y {@code uq_usuario_telefono_e164} no admite dos iguales. Al azar dentro
 * de {@code +5917}, tarde o temprano una fixtura elegia el numero fijo de otra prueba y daba un rojo que no era del
 * producto. {@link #PREFIJO} queda reservado para este generador: ningun numero fijo lo usa ({@code
 * TelefonosDePruebaTest} lo comprueba).
 */
public final class TelefonosDePrueba {

    static final String PREFIJO = "+5916";

    private static final int TOPE = 10_000_000;
    private static final AtomicInteger SIGUIENTE = new AtomicInteger();

    private TelefonosDePrueba() {}

    /** Un celular boliviano con forma valida ({@code +591} y ocho digitos) que nadie mas usa en esta corrida. */
    public static String unico() {
        int n = SIGUIENTE.incrementAndGet();
        if (n >= TOPE) {
            throw new IllegalStateException("Se agotaron los telefonos de prueba: no se repite ninguno.");
        }
        return PREFIJO + String.format("%07d", n);
    }
}
