package bo.aportaya.plataforma.documentos;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Dato;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * El documento como planilla: RFC 4180 con marca de orden de bytes (Excel lee los acentos) y los textos neutralizados
 * contra formulas ({@link TextoDePlanilla}).
 *
 * <p>Hay dos variantes porque una planilla lee el archivo segun el idioma de la computadora: en español de Bolivia separa
 * con punto y coma y usa coma decimal, y un archivo con comas y puntos le queda en una sola columna.
 */
public final class CsvDeDocumento implements EscritorDeDocumento {

    private static final String FIN = "\r\n";
    private static final Pattern NECESITA_COMILLAS = Pattern.compile("[,;|\"\\t\\r\\n]");

    private final char separador;
    private final char decimal;

    private CsvDeDocumento(char separador, char decimal) {
        this.separador = separador;
        this.decimal = decimal;
    }

    /** Para que lo abra una persona: separador «;» y decimal «,». */
    public static CsvDeDocumento paraPersonas() {
        return new CsvDeDocumento(';', ',');
    }

    /** Para que lo lea otro sistema: separador «,» y decimal «.». */
    public static CsvDeDocumento paraSistemas() {
        return new CsvDeDocumento(',', '.');
    }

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
            if (documento.verificacion().isPresent()) {
                renglon(
                        csv,
                        List.of(
                                texto("Código de verificación"),
                                texto(documento.verificacion().get().codigo())));
            }
            csv.flush();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return new Resumen(cuantas[0], medida.bytes(), medida.huella());
    }

    /** Lo que va entre comillas es texto; un numero nunca las necesita. */
    private record Celda(String valor, boolean numero) {}

    private static Celda texto(String valor) {
        return new Celda(TextoDePlanilla.neutralizar(valor), false);
    }

    private static Celda total(String valor) {
        return Celdas.esNumero(valor) ? new Celda(valor, true) : texto(valor);
    }

    private static List<Celda> celdas(List<Columna> columnas, List<String> fila, long numero) {
        Celdas.exigir(columnas, fila, numero);
        var celdas = new ArrayList<Celda>(fila.size());
        for (int i = 0; i < fila.size(); i++) {
            celdas.add(columnas.get(i).tipo() == Tipo.NUMERO ? new Celda(fila.get(i), true) : texto(fila.get(i)));
        }
        return celdas;
    }

    private void renglon(Writer csv, List<Celda> celdas) throws IOException {
        for (int i = 0; i < celdas.size(); i++) {
            if (i > 0) {
                csv.write(separador);
            }
            Celda celda = celdas.get(i);
            if (celda.numero()) {
                csv.write(celda.valor().replace('.', decimal));
            } else if (NECESITA_COMILLAS.matcher(celda.valor()).find()) {
                csv.write("\"" + celda.valor().replace("\"", "\"\"") + "\"");
            } else {
                csv.write(celda.valor());
            }
        }
        csv.write(FIN);
    }
}
