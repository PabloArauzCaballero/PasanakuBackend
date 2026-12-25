package bo.aportaya.publicidad.socios.dominio;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Una persona que finalmente posee o controla el negocio (E7, CU-143). La cascada es la del D.S. 4904, art. 17: quien
 * participa desde el umbral; si nadie llega, quien controla por otros medios; si tampoco, el maximo cargo gerencial.
 */
public record BeneficiarioFinal(
        UUID id,
        String nombre,
        String documento,
        Criterio criterio,
        BigDecimal porcentaje,
        boolean expuestoPoliticamente,
        String resultadoCribado) {

    /** El cien por ciento: el todo, no un umbral. */
    private static final BigDecimal EL_TOTAL = BigDecimal.TEN.pow(2);

    public enum Criterio {
        PARTICIPACION,
        CONTROL,
        ALTA_GERENCIA
    }

    public boolean cribadoLimpio() {
        return "SIN_COINCIDENCIA".equals(resultadoCribado) || "DESCARTADA".equals(resultadoCribado);
    }

    /** Solo los ultimos tres: alcanza para cotejar con el papel sin exponerlo. */
    /**
     * El numero del documento, que es lo que las listas comparan: «1234567-1A» se coteja como 1234567. Vacio si no tiene
     * cinco digitos seguidos (un pasaporte de letras): ahi solo se coteja el nombre.
     */
    public java.util.Optional<String> documentoParaCotejar() {
        return java.util.regex.Pattern.compile("\\d{5,15}")
                .matcher(documento)
                .results()
                .map(java.util.regex.MatchResult::group)
                .findFirst();
    }

    public String documentoEnmascarado() {
        return "***" + documento.substring(Math.max(0, documento.length() - 3));
    }

    /** 422 AP-CU143-14 si la declaracion no cumple la cascada; el detalle dice que regla y que fila. */
    public static void validar(List<BeneficiarioFinal> declarados, BigDecimal umbral) {
        BigDecimal suma = BigDecimal.ZERO;
        boolean hayOtroCriterio = false;
        for (int i = 0; i < declarados.size(); i++) {
            BeneficiarioFinal b = declarados.get(i);
            hayOtroCriterio |= b.criterio() != Criterio.ALTA_GERENCIA;
            if (b.criterio() == Criterio.PARTICIPACION
                    && (b.porcentaje() == null || b.porcentaje().compareTo(umbral) < 0)) {
                throw invalido("Por participacion se declara desde el " + umbral.toPlainString() + " %.", "UMBRAL", i);
            }
            if (b.porcentaje() != null) {
                if (b.porcentaje().signum() <= 0) {
                    throw invalido("El porcentaje tiene que ser mayor que cero.", "PORCENTAJE", i);
                }
                suma = suma.add(b.porcentaje());
            }
            for (int j = 0; j < i; j++) {
                if (declarados.get(j).documento().equalsIgnoreCase(b.documento())) {
                    throw invalido("Hay dos personas con el mismo documento.", "REPETIDO", i);
                }
            }
        }
        if (suma.compareTo(EL_TOTAL) > 0) {
            throw invalido("Las participaciones suman mas de 100 %.", "SUMA", 0);
        }
        for (int i = 0; hayOtroCriterio && i < declarados.size(); i++) {
            if (declarados.get(i).criterio() == Criterio.ALTA_GERENCIA) {
                throw invalido(
                        "El cargo gerencial se declara solo si nadie participa desde el umbral ni controla de otro modo.",
                        "CASCADA",
                        i);
            }
        }
    }

    private static ErrorDeSocio invalido(String mensaje, String regla, int fila) {
        return new ErrorDeSocio(
                422, "AP-CU143-14", mensaje, Map.of("campo", "beneficiarios", "regla", regla, "fila", fila));
    }

    @Override
    public String toString() {
        return "BeneficiarioFinal[" + id + "]";
    }
}
