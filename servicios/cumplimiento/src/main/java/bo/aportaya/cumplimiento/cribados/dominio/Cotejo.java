package bo.aportaya.cumplimiento.cribados.dominio;

import java.util.List;
import java.util.Objects;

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
            boolean mismoNit = nit != null && !nit.isBlank() && nit.equals(registro.nit());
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
}
