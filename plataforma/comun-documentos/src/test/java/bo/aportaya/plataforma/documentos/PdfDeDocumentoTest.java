package bo.aportaya.plataforma.documentos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.documentos.Documento.Columna;
import bo.aportaya.plataforma.documentos.Documento.Dato;
import bo.aportaya.plataforma.documentos.Documento.Tipo;
import bo.aportaya.plataforma.documentos.Documento.Verificacion;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureElement;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureNode;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Se relee lo que generamos, solo para comprobarlo: el codigo de produccion nunca abre un PDF. Datos sinteticos. */
class PdfDeDocumentoTest {

    private static final List<Columna> COLUMNAS =
            List.of(new Columna("Descripción", Tipo.TEXTO), new Columna("Importe", Tipo.NUMERO));

    private static byte[] escribir(Documento d, Filas filas) {
        var salida = new ByteArrayOutputStream();
        new PdfDeDocumento(20).escribir(d, filas, salida);
        return salida.toByteArray();
    }

    private static Documento extracto() {
        return new Documento(
                "Extracto de movimientos",
                List.of(new Dato("Titular", "Ñandú Peña Güiraldes")),
                COLUMNAS,
                List.of(new Dato("Total BOB", "-110.50")));
    }

    private static Filas filas(int cuantas) {
        return f -> {
            for (int i = 1; i <= cuantas; i++) {
                f.accept(List.of("Movimiento " + i, "-1250.00"));
            }
        };
    }

    private static String texto(byte[] pdf, int pagina) throws IOException {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            var lector = new PDFTextStripper();
            lector.setSortByPosition(true);
            lector.setStartPage(pagina);
            lector.setEndPage(pagina);
            return lector.getText(d);
        }
    }

    @Test
    @DisplayName("correcto: es texto que se puede copiar, con tildes y ñ, y el importe negativo intacto")
    void textoDeVerdad() throws IOException {
        String t = texto(escribir(extracto(), filas(1)), 1);

        assertThat(t)
                .contains(
                        "Extracto de movimientos",
                        "Titular: Ñandú Peña Güiraldes",
                        "Descripción",
                        "Movimiento 1",
                        "-1250,00",
                        "Total BOB: -110,50",
                        "Página 1 de 1");
    }

    @Test
    @DisplayName(
            "correcto: con varias páginas, cada una repite el encabezado y dice su número; los totales van al final")
    void variasPaginas() throws IOException {
        byte[] pdf = escribir(extracto(), filas(120));
        int paginas;
        try (PDDocument d = Loader.loadPDF(pdf)) {
            paginas = d.getNumberOfPages();
        }
        assertThat(paginas).isGreaterThan(2);
        var todo = new StringBuilder();
        for (int p = 1; p <= paginas; p++) {
            String t = texto(pdf, p);
            todo.append(t);
            assertThat(t).contains("Descripción", "Importe", "Página " + p + " de " + paginas);
            assertThat(t.contains("Total BOB")).isEqualTo(p == paginas);
        }
        for (int i = 1; i <= 120; i++) {
            assertThat(todo).containsPattern("Movimiento " + i + "\\s");
        }
    }

    @Test
    @DisplayName("accesible: idioma, título, y cada fila y celda en la estructura; el encabezado repetido no se relee")
    void etiquetado() throws IOException {
        try (PDDocument d = Loader.loadPDF(escribir(extracto(), filas(120)))) {
            var catalogo = d.getDocumentCatalog();
            assertThat(catalogo.getLanguage()).isEqualTo("es-BO");
            assertThat(catalogo.getMarkInfo().isMarked()).isTrue();
            assertThat(catalogo.getViewerPreferences().displayDocTitle()).isTrue();
            assertThat(d.getDocumentInformation().getTitle()).isEqualTo("Extracto de movimientos");

            var tipos = new ArrayList<String>();
            recorrer(catalogo.getStructureTreeRoot(), tipos);
            assertThat(Collections.frequency(tipos, "TR")).isEqualTo(121);
            assertThat(Collections.frequency(tipos, "TD")).isEqualTo(240);
            assertThat(Collections.frequency(tipos, "TH")).isEqualTo(2);

            // Cada marca de cada pagina apunta a su elemento: sin esto el lector de pantalla no la encuentra.
            var numeros = (COSArray) ((COSDictionary)
                            catalogo.getStructureTreeRoot().getCOSObject().getDictionaryObject(COSName.PARENT_TREE))
                    .getDictionaryObject(COSName.NUMS);
            assertThat(numeros.size()).isEqualTo(2 * d.getNumberOfPages());
            for (int p = 0; p < d.getNumberOfPages(); p++) {
                assertThat(numeros.getInt(2 * p)).isEqualTo(d.getPage(p).getStructParents());
                assertThat(((COSArray) numeros.getObject(2 * p + 1)).size()).isPositive();
            }
        }
    }

    private static void recorrer(PDStructureNode nodo, List<String> tipos) {
        for (Object hijo : nodo.getKids()) {
            if (hijo instanceof PDStructureElement e) {
                tipos.add(e.getStructureType());
                recorrer(e, tipos);
            }
        }
    }

    @Test
    @DisplayName("la fuente va embebida y con su tabla a Unicode")
    void fuenteEmbebida() throws IOException {
        try (PDDocument d = Loader.loadPDF(escribir(extracto(), filas(1)))) {
            var recursos = d.getPage(0).getResources();
            assertThat(recursos.getFontNames()).isNotEmpty();
            for (COSName nombre : recursos.getFontNames()) {
                var fuente = recursos.getFont(nombre);
                assertThat(fuente.isEmbedded()).isTrue();
                assertThat(fuente.getCOSObject().containsKey(COSName.TO_UNICODE))
                        .isTrue();
            }
        }
    }

    @Test
    @DisplayName("el código y su QR salen al final, con descripción, y el código también al pie de cada página")
    void verificacion() throws IOException {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(21, 21, BufferedImage.TYPE_INT_RGB), "png", png);
        var d = new Documento(
                "Extracto",
                List.of(),
                COLUMNAS,
                List.of(),
                Optional.of(new Verificacion("ABC-123", png.toByteArray())));

        byte[] pdf = escribir(d, filas(100));

        assertThat(texto(pdf, 1)).contains("Código de verificación: ABC-123");
        try (PDDocument leido = Loader.loadPDF(pdf)) {
            var ultima = leido.getPage(leido.getNumberOfPages() - 1).getResources();
            assertThat(ultima.getXObjectNames()).hasSize(1);
            var tipos = new ArrayList<String>();
            recorrer(leido.getDocumentCatalog().getStructureTreeRoot(), tipos);
            assertThat(tipos).contains("Figure");
        }
    }

    @Test
    @DisplayName("límite: un texto largo ocupa varias líneas y no se corta; una palabra sin espacios tampoco")
    void textoLargo() throws IOException {
        String largo = "palabra ".repeat(60) + "FIN " + "x".repeat(200) + "Z";
        String t = texto(escribir(extracto(), f -> f.accept(List.of(largo, "1.00"))), 1);
        assertThat(t).contains("FIN").contains("xZ");
        assertThat(t.replaceAll("[^x]", "")).hasSizeGreaterThanOrEqualTo(200);
    }

    @ParameterizedTest
    @DisplayName("límite: emoji, saltos, texto vacío e invisibles no rompen el documento ni invierten la lectura")
    @ValueSource(strings = {"Regalo \uD83C\uDF81 listo", "a\r\nb\tc", "", "\u202E00.001", "中文"})
    void textoRaro(String raro) throws IOException {
        assertThat(texto(escribir(extracto(), f -> f.accept(List.of(raro, "1.00"))), 1))
                .contains("1,00")
                .doesNotContain("\u202E");
    }

    @Test
    @DisplayName("límite: un importe muy largo se achica pero sale entero; si ni así entra, es un error")
    void importeLargo() throws IOException {
        var angosta = List.of(new Columna("D", Tipo.TEXTO, 9), new Columna("I", Tipo.NUMERO, 1));
        var d = new Documento("T", List.of(), angosta, List.of());
        assertThat(texto(escribir(d, f -> f.accept(List.of("x", "-1234567890.50"))), 1))
                .contains("-1234567890,50");
        assertThatThrownBy(() -> escribir(d, f -> f.accept(List.of("x", "9".repeat(40)))))
                .hasMessage("El numero de la celda 2 de la fila 1 no entra en su columna.");
    }

    @Test
    @DisplayName("inválido: pasar el tope de páginas corta en el acto con un error; nunca sale un extracto incompleto")
    void topeDePaginas() {
        var salida = new ByteArrayOutputStream();
        var pedidas = new AtomicInteger();

        assertThatThrownBy(() -> new PdfDeDocumento(2)
                        .escribir(
                                extracto(),
                                f -> {
                                    for (int i = 0; i < 1_000_000; i++) {
                                        pedidas.incrementAndGet();
                                        f.accept(List.of("x", "1.00"));
                                    }
                                },
                                salida))
                .isInstanceOf(DocumentoDemasiadoLargo.class)
                .hasMessageContaining("2 paginas");

        assertThat(pedidas.get()).isLessThan(200);
        assertThat(salida.size()).isZero();
    }

    @Test
    @DisplayName("inválido: las mismas exigencias que el CSV para la cantidad de celdas y los números")
    void filaInvalida() {
        assertThatThrownBy(() -> escribir(extracto(), f -> f.accept(List.of("x", "1,50"))))
                .hasMessage("La celda 2 de la fila 1 no es un numero.");
        assertThatThrownBy(() -> escribir(extracto(), f -> f.accept(List.of("x"))))
                .hasMessageContaining("1 celdas y hay 2 columnas");
    }

    @Test
    @DisplayName(
            "inválido: con dos en marcha, el tercero se rechaza sin escribir; al terminar o fallar se libera el turno")
    void aLaVez() {
        var tercero = new ByteArrayOutputStream();

        escribir(
                extracto(),
                uno -> escribir(extracto(), dos -> assertThatThrownBy(
                                () -> new PdfDeDocumento().escribir(extracto(), filas(1), tercero))
                        .isInstanceOf(DemasiadosDocumentosALaVez.class)));

        assertThat(tercero.size()).isZero();
        for (int i = 0; i <= PdfDeDocumento.MAXIMO_A_LA_VEZ; i++) {
            assertThatThrownBy(() -> escribir(extracto(), f -> f.accept(List.of("x", "mal"))))
                    .hasMessageContaining("no es un numero");
        }
        assertThat(escribir(extracto(), filas(1))).isNotEmpty();
    }

    @Test
    @DisplayName("límite: un texto más alto que la página sigue en la próxima, entero, y el resto del documento sale")
    void filaMasAltaQueLaPagina() throws IOException {
        var largo = new StringBuilder();
        for (int i = 1; i <= 2000; i++) {
            largo.append("p").append(i).append(' ');
        }
        byte[] pdf = escribir(extracto(), f -> {
            f.accept(List.of(largo.toString(), "7.00"));
            f.accept(List.of("La que sigue", "8.00"));
        });
        var todo = new StringBuilder();
        try (PDDocument d = Loader.loadPDF(pdf)) {
            assertThat(d.getNumberOfPages()).isGreaterThan(1);
            for (int p = 1; p <= d.getNumberOfPages(); p++) {
                todo.append(texto(pdf, p));
            }
        }
        for (int i = 1; i <= 2000; i++) {
            assertThat(todo).containsPattern("\\bp" + i + "\\b");
        }
        assertThat(todo).containsOnlyOnce("7,00").contains("La que sigue", "Total BOB: -110,50");
    }
}
