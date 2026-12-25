package bo.aportaya.plataforma.documentos;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import java.util.List;
import java.util.regex.Pattern;

/** Lo que cualquier formato le exige a una fila antes de escribirla. */
final class Celdas {

    private static final Pattern NUMERO = Pattern.compile("-?\\d+(\\.\\d+)?");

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

    /** Un numero con coma decimal, como se escribe en Bolivia y como sale en el CSV para personas; un texto, igual. */
    static String paraPersonas(String valor) {
        return esNumero(valor) ? valor.replace('.', ',') : valor;
    }

    static boolean esNumero(String valor) {
        return NUMERO.matcher(valor).matches();
    }
}
