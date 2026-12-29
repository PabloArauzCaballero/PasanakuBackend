package bo.aportaya.cumplimiento.cribados.dominio;

import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;

/**
 * El cotejo de una contraparte contra una instantanea de las listas (CU-143).
 *
 * <p>Coincide un registro si el documento es el mismo, si el nombre normalizado es identico (coincidencia exacta) o si la
 * similitud alcanza el umbral (coincidencia difusa), sobre el nombre completo o sobre su nucleo sin forma societaria y
 * con las palabras ordenadas (R0-H9, {@link NombreNormalizado#similitudParaCotejo}). El umbral es politica de cumplimiento, no una constante: llega
 * de la configuracion ({@code cumplimiento.cribado.umbral-similitud}) y esta PROPUESTO hasta que cumplimiento lo fije.
 *
 * <p>El documento se compara con {@link DocumentoNormalizado}: el mismo numero con otra extension o complemento tambien
 * coincide. La {@link Fuerza} (condicion 125) dice cuanto: FUERTE si es el mismo documento, o si el nombre se parece y ademas
 * coincide el numero o la fecha de nacimiento; A_REVISAR en lo demas. Ninguna se descarta sola.
 *
 * <p>Una coincidencia no es una condena: deja el cribado en {@code COINCIDENCIA_POTENCIAL} y lo resuelve una persona
 * (R-UIF-14). Por eso el resultado solo cuenta cuantas hubo, sin decir cuales: el motivo no sale de cumplimiento
 * (deber de reserva).
 */
public final class Cotejo {

    private Cotejo() {}

    /** Un registro de una lista: lo que el puerto entrega, ya normalizado. */
    public record Registro(NombreNormalizado nombre, DocumentoNormalizado documento, LocalDate nacimiento) {
        public Registro {
            Objects.requireNonNull(nombre, "nombre");
            Objects.requireNonNull(documento, "documento");
        }

        public Registro(NombreNormalizado nombre, String documento) {
            this(nombre, DocumentoNormalizado.de(documento), null);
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

    public enum Fuerza {
        NINGUNA,
        A_REVISAR,
        FUERTE
    }

    /** {@code fuerza} es la mayor entre todas las coincidencias. */
    public record Veredicto(Resultado resultado, int coincidencias, Fuerza fuerza) {
        /** Como se guarda: vacia si no hubo coincidencias. */
        public String fuerzaGuardada() {
            return fuerza == Fuerza.NINGUNA ? null : fuerza.name();
        }

        /** El veredicto de cotejar a dos partes en un mismo cribado: las coincidencias se suman. */
        public Veredicto sumar(Veredicto otro) {
            int total = coincidencias + otro.coincidencias;
            return de(total, fuerza.compareTo(otro.fuerza) >= 0 ? fuerza : otro.fuerza);
        }

        public static Veredicto de(List<Coincidente> encontrados) {
            return de(
                    encontrados.size(),
                    encontrados.stream()
                            .map(Coincidente::fuerza)
                            .max(Comparator.naturalOrder())
                            .orElse(Fuerza.NINGUNA));
        }

        private static Veredicto de(int total, Fuerza fuerza) {
            return new Veredicto(
                    total == 0 ? Resultado.SIN_COINCIDENCIA : Resultado.COINCIDENCIA_POTENCIAL, total, fuerza);
        }
    }

    public static Veredicto cotejar(
            NombreNormalizado nombre, String nit, Instantanea listas, double umbralDeSimilitud) {
        return cotejar(nombre, DocumentoNormalizado.de(nit), null, listas, umbralDeSimilitud);
    }

    /** {@code nacimiento} puede faltar: sin el, la fecha no suma ni resta. */
    public static Veredicto cotejar(
            NombreNormalizado nombre,
            DocumentoNormalizado documento,
            LocalDate nacimiento,
            Instantanea listas,
            double umbralDeSimilitud) {
        return cotejar(
                nombre,
                i -> documento.comparar(listas.registros().get(i).documento()),
                nacimiento,
                listas,
                umbralDeSimilitud);
    }

    /**
     * Para quien tiene el documento en otro servicio: {@code documento} dice como dio la comparacion contra el registro de
     * esa posicion, sin que el numero pase por aca.
     */
    public static Veredicto cotejar(
            NombreNormalizado nombre,
            IntFunction<DocumentoNormalizado.Comparacion> documento,
            LocalDate nacimiento,
            Instantanea listas,
            double umbralDeSimilitud) {
        return Veredicto.de(coincidentes(nombre, documento, nacimiento, listas, umbralDeSimilitud));
    }

    /** Un registro que coincidio, como dio su documento y cuanto pesa. */
    public record Coincidente(Registro registro, DocumentoNormalizado.Comparacion documento, Fuerza fuerza) {}

    public static List<Coincidente> coincidentes(
            NombreNormalizado nombre,
            IntFunction<DocumentoNormalizado.Comparacion> documento,
            LocalDate nacimiento,
            Instantanea listas,
            double umbralDeSimilitud) {
        if (umbralDeSimilitud <= 0.0 || umbralDeSimilitud > 1.0) {
            throw new IllegalArgumentException("El umbral de similitud va en (0, 1]");
        }
        List<Coincidente> encontrados = new ArrayList<>();
        for (int i = 0; i < listas.registros().size(); i++) {
            Registro registro = listas.registros().get(i);
            boolean mismoNombre = !nombre.estaVacio()
                    && (nombre.equals(registro.nombre())
                            || nombre.similitudParaCotejo(registro.nombre()) >= umbralDeSimilitud);
            boolean mismaFecha = nacimiento != null && nacimiento.equals(registro.nacimiento());
            var comparacion = documento.apply(i);
            Fuerza fuerza = fuerza(comparacion, mismoNombre, mismaFecha);
            if (fuerza != Fuerza.NINGUNA) {
                encontrados.add(new Coincidente(registro, comparacion, fuerza));
            }
        }
        return encontrados;
    }

    private static Fuerza fuerza(DocumentoNormalizado.Comparacion documento, boolean mismoNombre, boolean mismaFecha) {
        boolean mismoNumero = documento != DocumentoNormalizado.Comparacion.DISTINTO;
        if (documento == DocumentoNormalizado.Comparacion.IGUAL || (mismoNombre && (mismoNumero || mismaFecha))) {
            return Fuerza.FUERTE;
        }
        return mismoNumero || mismoNombre ? Fuerza.A_REVISAR : Fuerza.NINGUNA;
    }
}
