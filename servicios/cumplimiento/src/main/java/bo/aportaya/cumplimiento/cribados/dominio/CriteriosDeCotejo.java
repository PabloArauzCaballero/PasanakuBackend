package bo.aportaya.cumplimiento.cribados.dominio;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * La configuracion reservada del cotejo (condicion 125). Los valores los define Cumplimiento y llegan del entorno: el
 * repositorio no trae ninguno, ni por omision.
 *
 * <p>Las reglas van separadas por «;» y cada una es una o varias {@link Senal} unidas con «+»: se cumple si estan todas.
 */
public record CriteriosDeCotejo(
        double umbralDeSimilitud,
        List<Set<Senal>> reglasFuerte,
        List<Set<Senal>> reglasARevisar,
        List<String> palabrasSinPeso,
        int diasDeVigenciaDelDescarte) {

    /** Las variables de entorno, en el orden de {@link #leer}. */
    public static final List<String> VARIABLES = List.of(
            "CRIBADO_CRITERIOS_UMBRAL_SIMILITUD",
            "CRIBADO_CRITERIOS_REGLAS_FUERTE",
            "CRIBADO_CRITERIOS_REGLAS_REVISAR",
            "CRIBADO_CRITERIOS_PALABRAS_SIN_PESO",
            "CRIBADO_CRITERIOS_VIGENCIA_DESCARTE_DIAS");

    /** Lo que se puede comparar entre una persona o un negocio y un registro de lista. */
    public enum Senal {
        DOCUMENTO,
        NUMERO,
        NOMBRE,
        FECHA
    }

    public CriteriosDeCotejo {
        if (!(umbralDeSimilitud > 0.0 && umbralDeSimilitud <= 1.0)) {
            throw invalida(0);
        }
        if (diasDeVigenciaDelDescarte <= 0) {
            throw invalida(4);
        }
        reglasFuerte = List.copyOf(reglasFuerte);
        reglasARevisar = List.copyOf(reglasARevisar);
        palabrasSinPeso = List.copyOf(palabrasSinPeso);
    }

    /**
     * Vacio si no se configuro nada. Incompleta o mal escrita no es «sin configurar»: se rechaza, nombrando la variable y
     * nunca su valor.
     */
    public static Optional<CriteriosDeCotejo> leer(
            String umbral, String fuerte, String aRevisar, String palabras, String vigenciaDias) {
        List<String> crudos = Arrays.asList(umbral, fuerte, aRevisar, palabras, vigenciaDias);
        if (crudos.stream().allMatch(CriteriosDeCotejo::vacio)) {
            return Optional.empty();
        }
        for (int i = 0; i < crudos.size(); i++) {
            if (vacio(crudos.get(i))) {
                throw invalida(i);
            }
        }
        return Optional.of(new CriteriosDeCotejo(
                decimal(umbral), reglas(fuerte, 1), reglas(aRevisar, 2), frases(palabras), entero(vigenciaDias)));
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }

    private static double decimal(String texto) {
        try {
            return Double.parseDouble(texto.strip());
        } catch (NumberFormatException e) {
            throw invalida(0);
        }
    }

    private static int entero(String texto) {
        try {
            return Integer.parseInt(texto.strip());
        } catch (NumberFormatException e) {
            throw invalida(4);
        }
    }

    private static List<Set<Senal>> reglas(String texto, int variable) {
        List<Set<Senal>> reglas = Arrays.stream(texto.split(";"))
                .filter(r -> !r.isBlank())
                .map(r -> regla(r, variable))
                .toList();
        if (reglas.isEmpty()) {
            throw invalida(variable);
        }
        return reglas;
    }

    private static Set<Senal> regla(String texto, int variable) {
        EnumSet<Senal> senales = EnumSet.noneOf(Senal.class);
        for (String senal : texto.split("\\+", -1)) {
            try {
                senales.add(Senal.valueOf(senal.strip().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw invalida(variable);
            }
        }
        return senales;
    }

    private static List<String> frases(String texto) {
        return Arrays.stream(texto.split(";"))
                .map(f -> NombreNormalizado.de(f).valor())
                .filter(f -> !Objects.equals(f, ""))
                .toList();
    }

    private static IllegalStateException invalida(int variable) {
        return new IllegalStateException(
                "Configuracion reservada del cribado incompleta o invalida: " + VARIABLES.get(variable));
    }

    /** Cuanto pesa lo que coincidio. */
    public Cotejo.Fuerza fuerza(Set<Senal> presentes) {
        if (reglasFuerte.stream().anyMatch(presentes::containsAll)) {
            return Cotejo.Fuerza.FUERTE;
        }
        return reglasARevisar.stream().anyMatch(presentes::containsAll)
                ? Cotejo.Fuerza.A_REVISAR
                : Cotejo.Fuerza.NINGUNA;
    }

    @Override
    public String toString() {
        return "CriteriosDeCotejo[REDACTADO]";
    }
}
