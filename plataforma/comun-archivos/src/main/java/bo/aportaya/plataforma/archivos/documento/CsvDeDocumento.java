package bo.aportaya.plataforma.archivos.documento;

import bo.aportaya.plataforma.archivos.documento.Documento.Columna;
import bo.aportaya.plataforma.archivos.documento.Documento.Dato;
import bo.aportaya.plataforma.archivos.documento.Documento.Tipo;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

/**
 * El documento como planilla: RFC 4180 con marca de orden de bytes (Excel lee los acentos) y los textos neutralizados
 * contra formulas (OWASP CSV Injection).
 */
public final class CsvDeDocumento implements EscritorDeDocumento {

    private static final String FIN = "\r\n";
    /**
     * Cuenta el primer caracter visible: hay planillas que ignoran los espacios y los invisibles de adelante, y que leen los
     * signos de ancho completo (los cuatro ultimos) como los comunes.
     */
    private static final Pattern FORMULA =
            Pattern.compile("[\\s\\p{Z}\\p{Cf}]*[=+\\-@\uFF1D\uFF0B\uFF0D\uFF20]|[\\t\\r\\n]");

    private static final Pattern NUMERO = Pattern.compile("-?\\d+(\\.\\d+)?");
    private static final Pattern NECESITA_COMILLAS = Pattern.compile("[,;\"\\r\\n]");

    @Override
    public Resumen escribir(Documento documento, Filas filas, OutputStream salida) {
        var medida = new SalidaMedida(salida);
        var cuantas = new long[1];
        try {
            Writer csv = new BufferedWriter(new OutputStreamWriter(medida, StandardCharsets.UTF_8));
            csv.write('\uFEFF');
            renglon(csv, List.of(texto(documento.titulo())));
            for (Dato d : documento.datos()) {
                renglon(csv, List.of(texto(d.etiqueta()), texto(d.valor())));
            }
            csv.write(FIN);
            renglon(
                    csv,
                    documento.columnas().stream().map(c -> texto(c.titulo())).toList());
            filas.recorrer(fila -> {
                cuantas[0]++;
                try {
                    renglon(csv, celdas(documento.columnas(), fila, cuantas[0]));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
            if (!documento.totales().isEmpty()) {
                csv.write(FIN);
            }
            for (Dato t : documento.totales()) {
                renglon(csv, List.of(texto(t.etiqueta()), total(t.valor())));
            }
            csv.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Resumen(cuantas[0], medida.bytes(), medida.huella());
    }

    private static List<String> celdas(List<Columna> columnas, List<String> fila, long numero) {
        if (fila.size() != columnas.size()) {
            throw new IllegalArgumentException(
                    "La fila " + numero + " trae " + fila.size() + " celdas y hay " + columnas.size() + " columnas.");
        }
        var celdas = new java.util.ArrayList<String>(fila.size());
        for (int i = 0; i < fila.size(); i++) {
            celdas.add(columnas.get(i).tipo() == Tipo.NUMERO ? numero(fila.get(i), numero, i + 1) : texto(fila.get(i)));
        }
        return celdas;
    }

    /** Sale sin tocar, asi que tiene que SER un numero: es la unica celda que no se neutraliza. El valor no va al error. */
    private static String numero(String valor, long fila, int columna) {
        if (!valor.isEmpty() && !NUMERO.matcher(valor).matches()) {
            throw new IllegalArgumentException("La celda " + columna + " de la fila " + fila + " no es un numero.");
        }
        return valor;
    }

    private static String total(String valor) {
        return NUMERO.matcher(valor).matches() ? valor : texto(valor);
    }

    private static String texto(String valor) {
        return FORMULA.matcher(valor).lookingAt() ? "'" + valor : valor;
    }

    private static void renglon(Writer csv, List<String> celdas) throws IOException {
        for (int i = 0; i < celdas.size(); i++) {
            if (i > 0) {
                csv.write(',');
            }
            String celda = celdas.get(i);
            csv.write(NECESITA_COMILLAS.matcher(celda).find() ? "\"" + celda.replace("\"", "\"\"") + "\"" : celda);
        }
        csv.write(FIN);
    }
}
