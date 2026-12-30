package bo.aportaya.cumplimiento.cribados.dominio;

import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo.Senal;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * El cotejo de una contraparte contra una instantanea de las listas (CU-143).
 *
 * <p>Que cuenta como coincidencia y cuanto pesa lo dicen los {@link CriteriosDeCotejo}, que Cumplimiento define y llegan del
 * entorno. El documento se compara con {@link DocumentoNormalizado}.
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
            NombreNormalizado nombre, String nit, Instantanea listas, CriteriosDeCotejo criterios) {
        return cotejar(nombre, DocumentoNormalizado.de(nit), null, listas, criterios);
    }

    /** {@code nacimiento} puede faltar: sin el, la fecha no suma ni resta. */
    public static Veredicto cotejar(
            NombreNormalizado nombre,
            DocumentoNormalizado documento,
            LocalDate nacimiento,
            Instantanea listas,
            CriteriosDeCotejo criterios) {
        return cotejar(
                nombre, i -> documento.comparar(listas.registros().get(i).documento()), nacimiento, listas, criterios);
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
            CriteriosDeCotejo criterios) {
        return Veredicto.de(coincidentes(nombre, documento, nacimiento, listas, criterios));
    }

    /** Un registro que coincidio, como dio su documento y cuanto pesa. */
    public record Coincidente(Registro registro, DocumentoNormalizado.Comparacion documento, Fuerza fuerza) {}

    public static List<Coincidente> coincidentes(
            NombreNormalizado nombre,
            IntFunction<DocumentoNormalizado.Comparacion> documento,
            LocalDate nacimiento,
            Instantanea listas,
            CriteriosDeCotejo criterios) {
        List<Coincidente> encontrados = new ArrayList<>();
        for (int i = 0; i < listas.registros().size(); i++) {
            Registro registro = listas.registros().get(i);
            var comparacion = documento.apply(i);
            boolean mismoNombre = !nombre.estaVacio()
                    && (nombre.equals(registro.nombre())
                            || nombre.similitudParaCotejo(registro.nombre(), criterios.palabrasSinPeso())
                                    >= criterios.umbralDeSimilitud());
            Set<Senal> presentes = EnumSet.noneOf(Senal.class);
            if (comparacion == DocumentoNormalizado.Comparacion.IGUAL) {
                presentes.add(Senal.DOCUMENTO);
            }
            if (comparacion != DocumentoNormalizado.Comparacion.DISTINTO) {
                presentes.add(Senal.NUMERO);
            }
            if (mismoNombre) {
                presentes.add(Senal.NOMBRE);
            }
            if (nacimiento != null && nacimiento.equals(registro.nacimiento())) {
                presentes.add(Senal.FECHA);
            }
            Fuerza fuerza = criterios.fuerza(presentes);
            if (fuerza != Fuerza.NINGUNA) {
                encontrados.add(new Coincidente(registro, comparacion, fuerza));
            }
        }
        return encontrados;
    }
}
