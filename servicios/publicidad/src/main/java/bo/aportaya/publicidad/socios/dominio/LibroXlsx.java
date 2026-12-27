package bo.aportaya.publicidad.socios.dominio;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * CU-144 · el XLSX de la planilla del catalogo (OOXML: la primera hoja, celdas compartidas o en linea), sin dependencias
 * nuevas: un XLSX es un ZIP con XML. Se lee con StAX SIN DTD ni entidades externas (XXE) y con topes de tamano
 * descomprimido (bomba ZIP). Todo valor sale como TEXTO; la forma de la planilla la decide {@link PlanillaDeCatalogo}.
 */
final class LibroXlsx {

    /** Tope de TODO lo descomprimido del XLSX, tambien lo que no se lee (bomba ZIP, R0-641 #2). */
    static final long XML_MAXIMO = 20L * 1024 * 1024;

    private static final int ENTRADAS_MAXIMAS = 1000;
    private static final int COLUMNAS_DE_EXCEL = 16_384;

    private LibroXlsx() {}

    static byte[] plantilla(List<String> columnas, List<String> ejemplo) {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            poner(
                    zip,
                    "[Content_Types].xml",
                    """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">\
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>\
                    <Default Extension="xml" ContentType="application/xml"/>\
                    <Override PartName="/xl/workbook.xml" \
                    ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>\
                    <Override PartName="/xl/worksheets/sheet1.xml" \
                    ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""");
            poner(
                    zip,
                    "_rels/.rels",
                    """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">\
                    <Relationship Id="rId1" \
                    Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" \
                    Target="xl/workbook.xml"/></Relationships>""");
            poner(
                    zip,
                    "xl/workbook.xml",
                    """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" \
                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">\
                    <sheets><sheet name="catalogo" sheetId="1" r:id="rId1"/></sheets></workbook>""");
            poner(
                    zip,
                    "xl/_rels/workbook.xml.rels",
                    """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">\
                    <Relationship Id="rId1" \
                    Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" \
                    Target="worksheets/sheet1.xml"/></Relationships>""");
            var hoja = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
                    + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
            fila(hoja, 1, columnas);
            List<String> comentada = new ArrayList<>(ejemplo);
            comentada.set(0, "# " + comentada.get(0));
            fila(hoja, 2, comentada);
            hoja.append("</sheetData></worksheet>");
            poner(zip, "xl/worksheets/sheet1.xml", hoja.toString());
        } catch (IOException e) {
            throw new IllegalStateException("no se pudo armar la plantilla", e);
        }
        return bytes.toByteArray();
    }

    /**
     * Las celdas como texto. Una celda NUMERICA (sin tipo o {@code t="n"}: lo que Excel escribe para un numero o una
     * fecha) pasa por {@code numerica(columna, valor)}, que la normaliza segun la columna (R0-641 #11).
     */
    static List<List<String>> leer(byte[] datos, BiFunction<Integer, String, String> numerica) {
        if (TipoRealDeArchivo.de(datos).filter(TipoRealDeArchivo.ZIP::equals).isEmpty()) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El archivo no es un XLSX.");
        }
        Map<String, byte[]> partes = new HashMap<>();
        ZipAcotado.recorrer(
                new ByteArrayInputStream(datos),
                new ZipAcotado.Topes(XML_MAXIMO, XML_MAXIMO, ENTRADAS_MAXIMAS),
                e -> "xl/sharedStrings.xml".equals(e.getName()) || "xl/worksheets/sheet1.xml".equals(e.getName()),
                (e, contenido) -> {
                    if (contenido == null) {
                        throw new PlanillaDeCatalogo.PlanillaInvalida("El archivo descomprimido es demasiado grande.");
                    }
                    partes.put(e.getName(), contenido);
                });
        byte[] compartidas = partes.get("xl/sharedStrings.xml");
        byte[] hoja = partes.get("xl/worksheets/sheet1.xml");
        if (hoja == null) {
            throw new PlanillaDeCatalogo.PlanillaInvalida("El XLSX no tiene hoja.");
        }
        try {
            List<String> textos = compartidas == null ? List.of() : cadenasCompartidas(compartidas);
            return celdas(hoja, textos, numerica);
        } catch (XMLStreamException | RuntimeException ilegible) {
            if (ilegible instanceof PlanillaDeCatalogo.PlanillaInvalida p) {
                throw p;
            }
            throw new PlanillaDeCatalogo.PlanillaInvalida("El XLSX no se puede leer.");
        }
    }

    private static List<String> cadenasCompartidas(byte[] xml) throws XMLStreamException {
        List<String> salida = new ArrayList<>();
        XMLStreamReader r = lector(xml);
        StringBuilder actual = null;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT && "si".equals(r.getLocalName())) {
                actual = new StringBuilder();
            } else if (ev == XMLStreamConstants.START_ELEMENT && "t".equals(r.getLocalName()) && actual != null) {
                actual.append(r.getElementText());
            } else if (ev == XMLStreamConstants.END_ELEMENT && "si".equals(r.getLocalName()) && actual != null) {
                salida.add(actual.toString());
                actual = null;
            }
        }
        return salida;
    }

    private static List<List<String>> celdas(
            byte[] xml, List<String> compartidas, BiFunction<Integer, String, String> numerica)
            throws XMLStreamException {
        TreeMap<Integer, TreeMap<Integer, String>> porFila = new TreeMap<>();
        XMLStreamReader r = lector(xml);
        int filaActual = 0;
        String ref = null;
        String tipo = null;
        StringBuilder valor = null;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT) {
                switch (r.getLocalName()) {
                    case "row" -> {
                        String n = r.getAttributeValue(null, "r");
                        filaActual = n == null ? filaActual + 1 : Integer.parseInt(n);
                        if (filaActual > PlanillaDeCatalogo.FILAS_MAXIMAS + 50) {
                            throw new PlanillaDeCatalogo.PlanillaInvalida(
                                    "La planilla tiene mas de " + PlanillaDeCatalogo.FILAS_MAXIMAS + " filas.");
                        }
                    }
                    case "c" -> {
                        ref = r.getAttributeValue(null, "r");
                        tipo = r.getAttributeValue(null, "t");
                        valor = new StringBuilder();
                    }
                    case "v", "t" -> {
                        if (valor != null) {
                            valor.append(r.getElementText());
                        }
                    }
                    default -> {}
                }
            } else if (ev == XMLStreamConstants.END_ELEMENT && "c".equals(r.getLocalName()) && valor != null) {
                String texto = valor.toString();
                if ("s".equals(tipo)) {
                    int i = Integer.parseInt(texto.trim());
                    if (i < 0 || i >= compartidas.size()) {
                        throw new PlanillaDeCatalogo.PlanillaInvalida("El XLSX referencia un texto que no existe.");
                    }
                    texto = compartidas.get(i);
                }
                int columna = ref == null
                        ? porFila.computeIfAbsent(filaActual, k -> new TreeMap<>())
                                .size()
                        : columna(ref);
                if ((tipo == null || "n".equals(tipo)) && !texto.isBlank()) {
                    texto = numerica.apply(columna, texto.trim());
                }
                if (columna < 64) {
                    porFila.computeIfAbsent(filaActual, k -> new TreeMap<>()).put(columna, texto);
                }
                valor = null;
            }
        }
        List<List<String>> filas = new ArrayList<>();
        for (var celdasDeFila : porFila.values()) {
            List<String> f = new ArrayList<>();
            int max = celdasDeFila.isEmpty() ? 0 : celdasDeFila.lastKey() + 1;
            for (int i = 0; i < max; i++) {
                f.add(celdasDeFila.get(i));
            }
            filas.add(f);
        }
        return filas;
    }

    /** "C12" → 2. Una referencia mas alla de la ultima columna de Excel (XFD) no desborda: queda fuera de la hoja. */
    static int columna(String ref) {
        int n = 0;
        for (char c : ref.toCharArray()) {
            if (c < 'A' || c > 'Z') {
                break;
            }
            n = n * 26 + (c - 'A' + 1);
            if (n > COLUMNAS_DE_EXCEL) {
                return COLUMNAS_DE_EXCEL;
            }
        }
        return n - 1;
    }

    private static XMLStreamReader lector(byte[] xml) throws XMLStreamException {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return f.createXMLStreamReader(new ByteArrayInputStream(xml));
    }

    private static void poner(ZipOutputStream zip, String nombre, String xml) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(xml.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void fila(StringBuilder hoja, int n, List<String> valores) {
        hoja.append("<row r=\"").append(n).append("\">");
        for (int i = 0; i < valores.size(); i++) {
            String ref = (char) ('A' + i) + String.valueOf(n);
            hoja.append("<c r=\"")
                    .append(ref)
                    .append("\" t=\"inlineStr\"><is><t>")
                    .append(escapar(valores.get(i)))
                    .append("</t></is></c>");
        }
        hoja.append("</row>");
    }

    private static String escapar(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
