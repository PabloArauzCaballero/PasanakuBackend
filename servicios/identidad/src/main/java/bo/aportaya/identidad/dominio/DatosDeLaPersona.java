package bo.aportaya.identidad.dominio;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.time.Period;
import java.util.Map;

/**
 * CU-01 · la UNICA regla de nombre, apellido y fecha de nacimiento de una persona (R-SEG-31). La usan todas las altas; la
 * base repite el piso para lo que no pase por la aplicacion.
 *
 * <p>Los anos se cuentan restandolos a la fecha de hoy en La Paz: cumplirlos hoy alcanza, y quien nacio un 29 de febrero los
 * cumple el 1 de marzo del ano comun.
 */
public final class DatosDeLaPersona {
    /** La mayoria de edad (Codigo Civil, art. 4). La configuracion puede pedir mas, nunca menos. */
    public static final int MAYORIA_DE_EDAD = 18;

    /** Nadie vivo tiene mas: una fecha anterior es un error de tipeo. */
    public static final int EDAD_MAXIMA = 120;

    /** Que tiene de malo una fecha de nacimiento, si algo. */
    public enum Fecha {
        VALIDA,
        FALTA_O_FUTURA,
        DEMASIADO_ANTIGUA,
        MENOR
    }

    private DatosDeLaPersona() {}

    public static Fecha revisar(LocalDate fecha, LocalDate hoy, int edadMinima) {
        if (fecha == null || fecha.isAfter(hoy)) {
            return Fecha.FALTA_O_FUTURA;
        }
        if (fecha.isBefore(hoy.minusYears(EDAD_MAXIMA))) {
            return Fecha.DEMASIADO_ANTIGUA;
        }
        return fecha.isAfter(hoy.minusYears(edadMinima)) ? Fecha.MENOR : Fecha.VALIDA;
    }

    /** Los anos cumplidos; negativo si la fecha es futura (cuentas viejas mal cargadas). */
    public static Integer edad(LocalDate fecha, LocalDate hoy) {
        return fecha == null ? null : Period.between(fecha, hoy).getYears() - (fecha.isAfter(hoy) ? 1 : 0);
    }

    /** Sin espacios de mas ni caracteres invisibles: lo que se ve es lo que se guarda. */
    public static String limpiar(String nombre) {
        return nombre == null
                ? ""
                : nombre.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Z}]+", " ").strip();
    }

    /** Lo que exige el alta de una persona. El error dice el campo, para que la app lo marque. */
    public static void exigir(String nombres, String apellidos, LocalDate fecha, LocalDate hoy, int edadMinima) {
        exigirNombre(nombres, "nombres", "Escribi tu nombre.");
        exigirNombre(apellidos, "apellidos", "Escribi tu apellido.");
        switch (revisar(fecha, hoy, edadMinima)) {
            case FALTA_O_FUTURA, DEMASIADO_ANTIGUA ->
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 17), "Revisa tu fecha de nacimiento.", Map.of("campo", "fechaNacimiento"));
            case MENOR ->
                throw new ErrorDeNegocio(
                        CodigoError.de(1, 18),
                        "Para abrir una cuenta hay que tener " + edadMinima + " anos cumplidos.",
                        Map.of("campo", "fechaNacimiento", "edadMinima", edadMinima));
            case VALIDA -> {
                /* nada que decir */
            }
        }
    }

    private static void exigirNombre(String valor, String campo, String mensaje) {
        String limpio = limpiar(valor);
        if (limpio.length() < 2 || limpio.chars().noneMatch(Character::isLetter)) {
            throw new ErrorDeNegocio(CodigoError.de(1, 19), mensaje, Map.of("campo", campo));
        }
    }
}
