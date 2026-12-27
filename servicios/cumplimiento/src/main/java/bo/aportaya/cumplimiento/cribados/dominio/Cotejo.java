package bo.aportaya.cumplimiento.cribados.dominio;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * El cotejo de una contraparte contra una instantanea de las listas (CU-143).
 *
 * <p>Coincide un registro si el NIT es el mismo, si el nombre normalizado es identico (coincidencia exacta) o si la
 * similitud alcanza el umbral (coincidencia difusa), sobre el nombre completo o sobre su nucleo sin forma societaria y
 * con las palabras ordenadas (R0-H9, {@link NombreNormalizado#similitudParaCotejo}). El umbral es politica de cumplimiento, no una constante: llega
 * de la configuracion ({@code cumplimiento.cribado.umbral-similitud}) y esta PROPUESTO hasta que cumplimiento lo fije.
 *
 * <p>Una coincidencia no es una condena: deja el cribado en {@code COINCIDENCIA_POTENCIAL} y lo resuelve una persona
 * (R-UIF-14). Por eso el resultado solo cuenta cuantas hubo, sin decir cuales: el motivo no sale de cumplimiento
 * (deber de reserva).
 */
public final class Cotejo {

    private static final Pattern SIN_SIGNOS = Pattern.compile("[^A-Za-z0-9]");
    private static final Pattern NUMERO = Pattern.compile("\\d{5,}");
    private static final Pattern COMPLEMENTO = Pattern.compile("\\d[A-Z]");

    private Cotejo() {}

    /** Un registro de una lista: lo que el puerto entrega, ya normalizado. */
    public record Registro(NombreNormalizado nombre, String nit) {
        public Registro {
            Objects.requireNonNull(nombre, "nombre");
        }

        @Override
        public String toString() {
            return "Registro[REDACTADO]";
        }
    }

    /**
     * Las listas vigentes en el momento del cotejo. Se guardan sus versiones y si eran {@code simuladas}: lo cotejado
     * contra registros inventados no cuenta como control real.
     */
    public record Instantanea(List<Registro> registros, String versiones, boolean simuladas) {
        public Instantanea {
            registros = List.copyOf(registros);
            Objects.requireNonNull(versiones, "versiones");
        }
    }

    public enum Resultado {
        SIN_COINCIDENCIA,
        COINCIDENCIA_POTENCIAL
    }

    public record Veredicto(Resultado resultado, int coincidencias) {
        /** El veredicto de cotejar a dos partes en un mismo cribado: las coincidencias se suman. */
        public Veredicto sumar(Veredicto otro) {
            int total = coincidencias + otro.coincidencias;
            return new Veredicto(total == 0 ? Resultado.SIN_COINCIDENCIA : Resultado.COINCIDENCIA_POTENCIAL, total);
        }
    }

    public static Veredicto cotejar(
            NombreNormalizado nombre, String nit, Instantanea listas, double umbralDeSimilitud) {
        if (umbralDeSimilitud <= 0.0 || umbralDeSimilitud > 1.0) {
            throw new IllegalArgumentException("El umbral de similitud va en (0, 1]");
        }
        int coincidencias = 0;
        for (Registro registro : listas.registros()) {
            boolean mismoNit = mismoDocumento(nit, registro.nit());
            boolean mismoNombre = !nombre.estaVacio()
                    && (nombre.equals(registro.nombre())
                            || nombre.similitudParaCotejo(registro.nombre()) >= umbralDeSimilitud);
            if (mismoNit || mismoNombre) {
                coincidencias++;
            }
        }
        return new Veredicto(
                coincidencias == 0 ? Resultado.SIN_COINCIDENCIA : Resultado.COINCIDENCIA_POTENCIAL, coincidencias);
    }

    /**
     * El mismo documento aunque cambien los guiones o las mayusculas («AB-1234» y «ab1234»), o aunque uno sea solo el
     * numero y el otro traiga la extension o el complemento («1234567LP», «1234567-1A», «12345671A»). Ante la duda
     * coincide: una coincidencia de mas la resuelve una persona. Dos documentos con letras distintas no son el mismo.
     */
    static boolean mismoDocumento(String uno, String otro) {
        if (uno == null || otro == null) {
            return false;
        }
        String a = SIN_SIGNOS.matcher(uno).replaceAll("").toUpperCase(Locale.ROOT);
        String b = SIN_SIGNOS.matcher(otro).replaceAll("").toUpperCase(Locale.ROOT);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return a.equals(b) || esElNumeroDe(a, otro, b) || esElNumeroDe(b, uno, a);
    }

    /** {@code numero}, si es solo digitos, es el del documento; el complemento pegado agrega un digito y una letra. */
    private static boolean esElNumeroDe(String numero, String documento, String sinSignos) {
        if (!NUMERO.matcher(numero).matches()) {
            return false;
        }
        return numero.equals(numeroDe(documento))
                || (sinSignos.startsWith(numero)
                        && COMPLEMENTO
                                .matcher(sinSignos.substring(numero.length()))
                                .matches());
    }

    /** La primera corrida de cinco digitos o mas; vacio si no hay. */
    private static String numeroDe(String documento) {
        Matcher numero = NUMERO.matcher(documento);
        return numero.find() ? numero.group() : "";
    }
}
