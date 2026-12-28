package bo.aportaya.plataforma.documentos;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import java.util.List;
import java.util.regex.Pattern;

/** Lo que cualquier formato le exige a una fila antes de escribirla. */
final class Celdas {

    private static final Pattern NUMERO = Pattern.compile("-?\\d+(\\.\\d+)?");

    /** Cada posicion de la parte entera a la que le quedan grupos de tres enteros por delante. */
    private static final Pattern MILES = Pattern.compile("(?<=\\d)(?=(\\d{3})+$)");

    private Celdas() {}

    /** Una celda por columna, y en las de numero, un decimal exacto o nada. El valor no va al error (regla 90.2.1). */
    static void exigir(List<Columna> columnas, List<String> fila, long numero) {
        if (fila.size() != columnas.size()) {
            throw new IllegalArgumentException(
                    "La fila " + numero + " trae " + fila.size() + " celdas y hay " + columnas.size() + " columnas.");
        }
        for (int i = 0; i < fila.size(); i++) {
            String valor = fila.get(i);
            if (columnas.get(i).tipo() == Tipo.NUMERO && !valor.isEmpty() && !esNumero(valor)) {
                throw new IllegalArgumentException(
                        "La celda " + (i + 1) + " de la fila " + numero + " no es un numero.");
            }
        }
    }

    /**
     * Un importe como se lee en Bolivia, para el PDF: {@code 1.234.567,89}. Los miles se separan solo si trae decimales: un
     * numero entero puede ser un numero de cuenta o un año. Un texto, igual.
     */
    static String paraPersonas(String valor) {
        if (!esNumero(valor)) {
            return valor;
        }
        int punto = valor.indexOf('.');
        return punto < 0
                ? valor
                : MILES.matcher(valor.substring(0, punto)).replaceAll(".") + ',' + valor.substring(punto + 1);
    }

    static boolean esNumero(String valor) {
        return NUMERO.matcher(valor).matches();
    }
}
