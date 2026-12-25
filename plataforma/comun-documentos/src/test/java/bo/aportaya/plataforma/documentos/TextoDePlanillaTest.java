package bo.aportaya.plataforma.documentos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Lo que alguien escribe en un concepto no se ejecuta en la computadora de otro, lo abra como lo abra. */
class TextoDePlanillaTest {

    static Stream<Arguments> peligrosos() {
        return Stream.of(
                Arguments.of("=1+1", "'=1+1"),
                Arguments.of("+1", "'+1"),
                Arguments.of("-1", "'-1"),
                Arguments.of("@SUM(A1)", "'@SUM(A1)"),
                Arguments.of(" =1+1", " '=1+1"),
                Arguments.of("\t=1+1", "'\t'=1+1"),
                Arguments.of("\u00A0=1+1", "\u00A0'=1+1"),
                Arguments.of("\u200B=1+1", "\u200B'=1+1"),
                Arguments.of("\uFEFF@x", "\uFEFF'@x"),
                Arguments.of("\u0001=1+1", "\u0001'=1+1"),
                Arguments.of("\u3164=1+1", "\u3164'=1+1"),
                Arguments.of("\uFF1D1", "'\uFF1D1"),
                Arguments.of("\uFF0D1", "'\uFF0D1"),
                Arguments.of("pago;=1+1;fin", "pago;'=1+1;fin"),
                Arguments.of("pago\t=1+1", "pago\t'=1+1"),
                Arguments.of("pago;\n\u200B=1+1", "pago;\n\u200B'=1+1"),
                Arguments.of("pago;\"=1+1\"", "pago;\"'=1+1\""),
                Arguments.of("a|@x,+1", "a|'@x,'+1"),
                Arguments.of("pago =1+1 fin", "pago '=1+1 fin"),
                Arguments.of("a:=1+1:b", "a:'=1+1:b"),
                Arguments.of("pago =\u00A01+1 fin", "pago '=\u00A01+1 fin"),
                Arguments.of("a:= 1+1", "a:'= 1+1"),
                Arguments.of("pago +\u00A01", "pago '+\u00A01"));
    }

    @ParameterizedTest
    @MethodSource("peligrosos")
    @DisplayName("rechaza · un texto que la planilla ejecutaría lleva la marca de texto pegada al signo")
    void neutraliza(String texto, String esperado) {
        assertThat(TextoDePlanilla.neutralizar(texto)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @DisplayName("un texto común no se toca, aunque lleve signos o separadores adentro")
    @ValueSource(
            strings = {
                "Retiro de saldo - orden 1",
                " Recarga",
                "A=B",
                "",
                "Año 2026",
                "uno; dos, tres",
                "'=ya",
                "Nota: a - b",
                "de 10:30 a 11"
            })
    void respeta(String texto) {
        assertThat(TextoDePlanilla.neutralizar(texto)).isEqualTo(texto);
    }

    @Test
    @DisplayName("límite: un texto hostil enorme se procesa en una pasada")
    void textoEnorme() {
        assertThat(TextoDePlanilla.neutralizar(";\n".repeat(500_000) + "=1")).endsWith(";\n'=1");
    }

    private static final List<String> HOSTILES = List.of(
            "pago;=1+1;fin",
            "pago\t=1+1\tfin",
            "pago,=1+1,fin",
            "pago|=1+1|fin",
            "pago\n=1+1\nfin",
            "pago;\n=1+1",
            "pago\";=1+1;\"fin",
            "pago;\"=1+1\";fin",
            "\";=1+1",
            "\"\"=1+1",
            "\t=1+1",
            "\r=1+1",
            ";;=1+1",
            "a;\u0001=1+1",
            "a;\u3164=1+1",
            "a; ' ;=1+1",
            "pago =1+1 fin",
            "a:=1+1:b",
            "a: \u200B=1+1",
            "pago =\u00A01+1 fin",
            "a:= 1+1:b");

    @Test
    @DisplayName("rechaza · se abra con el separador que se abra, ninguna celda empieza como fórmula")
    void ningunSeparadorLaEjecuta() {
        var columnas =
                List.of(new Columna("N", Tipo.NUMERO), new Columna("A", Tipo.TEXTO), new Columna("B", Tipo.TEXTO));
        for (var formato : List.of(CsvDeDocumento.paraSistemas(), CsvDeDocumento.paraPersonas())) {
            var salida = new ByteArrayOutputStream();
            formato.escribir(
                    new Documento("T", List.of(), columnas, List.of()),
                    f -> HOSTILES.forEach(h -> f.accept(List.of("1.00", h, h))),
                    salida);
            String archivo = salida.toString(StandardCharsets.UTF_8).substring(1);
            for (char separador : new char[] {',', ';', '\t', '|', ' ', ':'}) {
                for (boolean conComillas : new boolean[] {true, false}) {
                    assertThat(leer(archivo, separador, conComillas))
                            .as("separador «%s», comillas %s", separador, conComillas)
                            .noneMatch(c -> c.replaceAll("^[\\s\"\\p{Cc}\\p{Cf}\\u3164]+", "")
                                    .matches("(?s)[=+@-].*"));
                }
            }
        }
    }

    /** Lee como una planilla: las comillas protegen solo si abren la celda; o sin mirarlas, que es el peor caso. */
    private static List<String> leer(String archivo, char separador, boolean conComillas) {
        var celdas = new ArrayList<String>();
        var celda = new StringBuilder();
        boolean dentro = false;
        for (int i = 0; i < archivo.length(); i++) {
            char c = archivo.charAt(i);
            if (conComillas && c == '"' && (dentro || celda.isEmpty())) {
                if (dentro && i + 1 < archivo.length() && archivo.charAt(i + 1) == '"') {
                    celda.append('"');
                    i++;
                } else {
                    dentro = !dentro;
                }
            } else if (!dentro && (c == separador || c == '\r' || c == '\n')) {
                celdas.add(celda.toString());
                celda.setLength(0);
            } else {
                celda.append(c);
            }
        }
        celdas.add(celda.toString());
        return celdas;
    }
}
