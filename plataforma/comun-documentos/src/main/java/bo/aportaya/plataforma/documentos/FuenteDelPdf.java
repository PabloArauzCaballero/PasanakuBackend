package bo.aportaya.plataforma.documentos;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/**
 * Liberation Sans (licencia SIL OFL 1.1), que viene dentro de PDFBox: cubre tildes y ñ, y sus cifras tienen todas el mismo
 * ancho, asi los importes quedan alineados. Se embebe solo lo usado, con su tabla a Unicode: el texto se puede copiar,
 * buscar y leer en voz alta.
 */
final class FuenteDelPdf {

    private static final String RECURSO = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final Pattern ESPACIOS = Pattern.compile("[\\s\\p{Z}\\p{Cc}]+");
    /** Invisibles, entre ellos los que invierten el sentido de lectura y pueden disfrazar un importe. */
    private static final Pattern INVISIBLES = Pattern.compile("\\p{Cf}+");

    private static final String SIN_DIBUJO = "";
    private static final float MIL = 1000f;

    private final PDFont fuente;
    private final Map<Integer, String> dibujables = new HashMap<>();

    FuenteDelPdf(PDDocument pdf) throws IOException {
        try (InputStream ttf = PDDocument.class.getResourceAsStream(RECURSO)) {
            if (ttf == null) {
                throw new IllegalStateException("PDFBox ya no trae " + RECURSO);
            }
            this.fuente = PDType0Font.load(pdf, ttf, true);
        }
    }

    PDFont fuente() {
        return fuente;
    }

    /** El texto en una linea y solo con lo que la fuente sabe dibujar: lo que no sabe dibujar (un emoji) se quita, no rompe el documento. */
    String limpiar(String texto) {
        String plano = INVISIBLES
                .matcher(Normalizer.normalize(texto, Normalizer.Form.NFC))
                .replaceAll("");
        var salida = new StringBuilder(plano.length());
        plano.codePoints()
                .forEach(c -> salida.append(
                        Character.isWhitespace(c) ? " " : dibujables.computeIfAbsent(c, this::dibujable)));
        String limpio = ESPACIOS.matcher(salida).replaceAll(" ").strip();
        // Si lo quitado era todo lo que seguia a «:», no queda el signo colgando.
        return limpio.endsWith(":") && !plano.stripTrailing().endsWith(":")
                ? limpio.substring(0, limpio.length() - 1).stripTrailing()
                : limpio;
    }

    private String dibujable(int c) {
        String letra = Character.toString(c);
        try {
            fuente.encode(letra);
            return letra;
        } catch (IllegalArgumentException | IOException sinGlifo) {
            return SIN_DIBUJO;
        }
    }

    float ancho(String limpio, float cuerpo) throws IOException {
        return fuente.getStringWidth(limpio) / MIL * cuerpo;
    }

    /** Parte en lineas que entran en el ancho, por palabras; una palabra mas larga que la linea se parte por letra. */
    List<String> lineas(String texto, float cuerpo, float maximo) throws IOException {
        var lineas = new ArrayList<String>();
        var actual = new StringBuilder();
        for (String palabra : limpiar(texto).split(" ")) {
            String junta = actual.isEmpty() ? palabra : actual + " " + palabra;
            if (ancho(junta, cuerpo) <= maximo) {
                actual.setLength(0);
                actual.append(junta);
                continue;
            }
            if (!actual.isEmpty()) {
                lineas.add(actual.toString());
                actual.setLength(0);
            }
            for (int c : palabra.codePoints().toArray()) {
                String letra = Character.toString(c);
                if (!actual.isEmpty() && ancho(actual + letra, cuerpo) > maximo) {
                    lineas.add(actual.toString());
                    actual.setLength(0);
                }
                actual.append(letra);
            }
        }
        lineas.add(actual.toString());
        return lineas;
    }
}
