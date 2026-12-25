package bo.aportaya.plataforma.documentos;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode;
import org.apache.pdfbox.pdmodel.common.PDNumberTreeNode;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDMarkInfo;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureElement;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureTreeRoot;
import org.apache.pdfbox.pdmodel.documentinterchange.taggedpdf.StandardStructureTypes;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.viewerpreferences.PDViewerPreferences;

/**
 * Las paginas de un PDF etiquetado: cada texto queda atado a su lugar en la estructura (titulo, tabla, fila, celda), que es
 * lo que un lector de pantalla recorre. Lo repetido en cada pagina va como adorno y no se lee dos veces.
 *
 * <p>Solo genera: no hay forma de abrir un PDF que venga de afuera.
 */
final class LienzoPdf implements AutoCloseable {

    static final float MARGEN = 40f;
    private static final float ALTO_DEL_PIE = 24f;
    private static final float CUERPO_DEL_PIE = 7f;
    private static final float GRIS_DE_FONDO = 0.92f;
    private static final float PDF_1_7 = 1.7f;

    private final PDDocument pdf;
    private final FuenteDelPdf fuente;
    private final PDRectangle hoja;
    private final int maximoDePaginas;
    private final PDStructureTreeRoot raiz = new PDStructureTreeRoot();
    private final PDStructureElement cuerpo;
    private final COSArray numerosDePagina = new COSArray();
    private COSArray etiquetasDeLaPagina;
    private PDPage pagina;
    private PDPageContentStream trazo;
    private float y;

    LienzoPdf(String titulo, boolean apaisado, int maximoDePaginas) throws IOException {
        this.pdf = new PDDocument(IOUtils.createTempFileOnlyStreamCache());
        this.maximoDePaginas = maximoDePaginas;
        this.hoja = apaisado ? new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()) : PDRectangle.A4;
        this.fuente = new FuenteDelPdf(pdf);
        this.cuerpo = new PDStructureElement(StandardStructureTypes.DOCUMENT, raiz);
        raiz.appendKid(cuerpo);
        pdf.getDocument().setVersion(PDF_1_7);
        pdf.getDocumentInformation().setTitle(titulo);
        var catalogo = pdf.getDocumentCatalog();
        catalogo.setLanguage(Locale.of("es", "BO").toLanguageTag());
        catalogo.setStructureTreeRoot(raiz);
        var marcado = new PDMarkInfo();
        marcado.setMarked(true);
        catalogo.setMarkInfo(marcado);
        var vista = new PDViewerPreferences(new COSDictionary());
        vista.setDisplayDocTitle(true);
        catalogo.setViewerPreferences(vista);
        nuevaPagina();
    }

    FuenteDelPdf fuente() {
        return fuente;
    }

    float ancho() {
        return hoja.getWidth() - 2 * MARGEN;
    }

    float alto() {
        return hoja.getHeight() - 2 * MARGEN - ALTO_DEL_PIE;
    }

    PDStructureElement hijo(PDStructureElement padre, String tipo) {
        var elemento = new PDStructureElement(tipo, padre);
        padre.appendKid(elemento);
        return elemento;
    }

    PDStructureElement cuerpo() {
        return cuerpo;
    }

    boolean entra(float alto) {
        return alto <= libre();
    }

    /** Lo que queda libre en la pagina. */
    float libre() {
        return y - MARGEN - ALTO_DEL_PIE;
    }

    void bajar(float cuanto) {
        y -= cuanto;
    }

    void nuevaPagina() throws IOException {
        if (pdf.getNumberOfPages() == maximoDePaginas) {
            throw new DocumentoDemasiadoLargo(maximoDePaginas);
        }
        if (trazo != null) {
            trazo.close();
        }
        pagina = new PDPage(hoja);
        pagina.setStructParents(pdf.getNumberOfPages());
        pdf.addPage(pagina);
        etiquetasDeLaPagina = new COSArray();
        numerosDePagina.add(COSInteger.get(pdf.getNumberOfPages() - 1L));
        numerosDePagina.add(etiquetasDeLaPagina);
        trazo = new PDPageContentStream(pdf, pagina);
        y = hoja.getHeight() - MARGEN;
    }

    /** Escribe las lineas como un solo contenido de {@code elemento}; sin elemento, como adorno. {@code x} desde el margen. */
    void texto(
            PDStructureElement elemento,
            List<String> lineas,
            float x,
            float bajada,
            float cuerpoDeLetra,
            float interlinea)
            throws IOException {
        abrirMarca(elemento);
        trazo.beginText();
        trazo.setFont(fuente.fuente(), cuerpoDeLetra);
        trazo.setLeading(interlinea);
        trazo.newLineAtOffset(MARGEN + x, y - bajada - cuerpoDeLetra);
        for (String linea : lineas) {
            trazo.showText(linea);
            trazo.newLine();
        }
        trazo.endText();
        trazo.endMarkedContent();
    }

    void imagen(PDStructureElement figura, byte[] png, String nombre, float lado) throws IOException {
        var imagen = PDImageXObject.createFromByteArray(pdf, png, nombre);
        abrirMarca(figura);
        trazo.drawImage(imagen, MARGEN, y - lado, lado, lado);
        trazo.endMarkedContent();
    }

    void fondo(float alto) throws IOException {
        abrirMarca(null);
        trazo.saveGraphicsState();
        trazo.setNonStrokingColor(GRIS_DE_FONDO);
        trazo.addRect(MARGEN, y - alto, ancho(), alto);
        trazo.fill();
        trazo.restoreGraphicsState();
        trazo.endMarkedContent();
    }

    private void abrirMarca(PDStructureElement elemento) throws IOException {
        if (elemento == null) {
            trazo.beginMarkedContent(COSName.ARTIFACT);
            return;
        }
        int marca = etiquetasDeLaPagina.size();
        elemento.setPage(pagina);
        elemento.appendKid(marca);
        etiquetasDeLaPagina.add(elemento.getCOSObject());
        trazo.beginMarkedContent(COSName.getPDFName(elemento.getStructureType()), marca);
    }

    /** Numera las paginas (recien ahora se sabe cuantas son) y guarda. */
    void terminar(String leyenda, OutputStream salida) throws IOException {
        trazo.close();
        trazo = null;
        int total = pdf.getNumberOfPages();
        for (int i = 0; i < total; i++) {
            String numero = "Página " + (i + 1) + " de " + total;
            try (var pie = new PDPageContentStream(pdf, pdf.getPage(i), AppendMode.APPEND, true, true)) {
                pie.beginMarkedContent(COSName.ARTIFACT);
                escribirEnElPie(pie, leyenda, MARGEN);
                escribirEnElPie(pie, numero, hoja.getWidth() - MARGEN - fuente.ancho(numero, CUERPO_DEL_PIE));
                pie.endMarkedContent();
            }
        }
        var arbol = new COSDictionary();
        arbol.setItem(COSName.NUMS, numerosDePagina);
        raiz.setParentTree(new PDNumberTreeNode(arbol, COSArray.class));
        raiz.setParentTreeNextKey(total);
        pdf.save(salida);
    }

    private void escribirEnElPie(PDPageContentStream pie, String texto, float x) throws IOException {
        pie.beginText();
        pie.setFont(fuente.fuente(), CUERPO_DEL_PIE);
        pie.newLineAtOffset(x, MARGEN);
        pie.showText(texto);
        pie.endText();
    }

    @Override
    public void close() throws IOException {
        if (trazo != null) {
            trazo.close();
        }
        pdf.close();
    }
}
