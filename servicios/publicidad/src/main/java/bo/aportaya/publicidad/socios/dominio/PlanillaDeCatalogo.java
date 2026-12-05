package bo.aportaya.publicidad.socios.dominio;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * CU-144 · la planilla del catalogo: las columnas del contrato (en su orden), la plantilla y el lector, en CSV (RFC 4180,
 * UTF-8, comas, comillas dobles) y XLSX (OOXML: la primera hoja, celdas compartidas o en linea). Sin dependencias
 * nuevas: un XLSX es un ZIP con XML, y se lee con StAX SIN DTD ni entidades externas (XXE) y con topes de tamano
 * descomprimido (bomba ZIP). Todo valor se lee como TEXTO, tal cual: la validacion es de {@link ValidadorDeFila}.
 * Las lineas que empiezan con {@code #} son comentarios (la fila de ejemplo de la plantilla) y no cuentan.
 */
public final class PlanillaDeCatalogo {

    public static final List<String> COLUMNAS =
            List.of("titulo", "texto", "precio", "stock", "entregaEstimadaDias", "categoria", "imagen", "vigenteHasta");
    public static final int FILAS_MAXIMAS = 500;
    public static final String TIPO_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** Fila de ejemplo SINTETICA (no es un producto real); va comentada. */
    static final List<String> EJEMPLO =
            List.of("Taza de ejemplo", "Ceramica, 300 ml", "45.00", "10", "3", "HOGAR", "taza.jpg", "");

    private static final long XML_MAXIMO = 20L * 1024 * 1024;

    private PlanillaDeCatalogo() {}

    /** La planilla no sigue la plantilla (formato, encabezados o mas de 500 filas): 422 AP-CU144-01 arriba. */
    public static class PlanillaInvalida extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public PlanillaInvalida(String mensaje) {
            super(mensaje);
        }
    }

    // ------------------------------------------------------------------ plantilla

    public static byte[] plantillaCsv() {
        String cabecera = String.join(",", COLUMNAS);
        String ejemplo = "# "
                + String.join(
                        ",", EJEMPLO.stream().map(PlanillaDeCatalogo::citar).toList());
        return ("﻿" + cabecera + "\r\n" + ejemplo + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] plantillaXlsx() {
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
            fila(hoja, 1, COLUMNAS);
            List<String> comentada = new ArrayList<>(EJEMPLO);
            comentada.set(0, "# " + comentada.get(0));
            fila(hoja, 2, comentada);
            hoja.append("</sheetData></worksheet>");
            poner(zip, "xl/worksheets/sheet1.xml", hoja.toString());
        } catch (IOException e) {
            throw new IllegalStateException("no se pudo armar la plantilla", e);
        }
        return bytes.toByteArray();
    }

    // ------------------------------------------------------------------ lector

    /** Las filas de datos (sin encabezado ni comentarios), cada una columna → texto; vacio = null. */
    public static List<Map<String, String>> leer(byte[] datos, String formato) {
        List<List<String>> crudas = "XLSX".equals(formato) ? leerXlsx(datos) : leerCsv(datos);
        if (crudas.isEmpty()) {
            throw new PlanillaInvalida("La planilla esta vacia.");
        }
        List<String> cabecera =
                crudas.get(0).stream().map(c -> c == null ? "" : c.trim()).toList();
        while (!cabecera.isEmpty() && cabecera.get(cabecera.size() - 1).isEmpty()) {
            cabecera = cabecera.subList(0, cabecera.size() - 1);
        }
        if (!cabecera.equals(COLUMNAS)) {
            throw new PlanillaInvalida("Los encabezados no son los de la plantilla.");
        }
        List<Map<String, String>> filas = new ArrayList<>();
        for (List<String> cruda : crudas.subList(1, crudas.size())) {
            if (cruda.stream().allMatch(c -> c == null || c.isBlank())) {
                continue;
            }
            if (cruda.get(0) != null && cruda.get(0).startsWith("#")) {
                continue;
            }
            for (int i = COLUMNAS.size(); i < cruda.size(); i++) {
                if (cruda.get(i) != null && !cruda.get(i).isBlank()) {
                    throw new PlanillaInvalida("Una fila tiene mas columnas que la plantilla.");
                }
            }
            Map<String, String> fila = new LinkedHashMap<>();
            for (int i = 0; i < COLUMNAS.size(); i++) {
                String v = i < cruda.size() ? cruda.get(i) : null;
                fila.put(COLUMNAS.get(i), v == null || v.isBlank() ? null : v.trim());
            }
            filas.add(fila);
            if (filas.size() > FILAS_MAXIMAS) {
                throw new PlanillaInvalida("La planilla tiene mas de " + FILAS_MAXIMAS + " filas.");
            }
        }
        return filas;
    }

    static List<List<String>> leerCsv(byte[] datos) {
        if (TipoRealDeArchivo.de(datos).filter(TipoRealDeArchivo.CSV::equals).isEmpty()) {
            throw new PlanillaInvalida("El archivo no es un CSV de texto.");
        }
        String texto = new String(datos, StandardCharsets.UTF_8);
        if (texto.startsWith("﻿")) {
            texto = texto.substring(1);
        }
        List<List<String>> filas = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        StringBuilder celda = new StringBuilder();
        boolean entreComillas = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (entreComillas) {
                if (c == '"' && i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                    celda.append('"');
                    i++;
                } else if (c == '"') {
                    entreComillas = false;
                } else {
                    celda.append(c);
                }
            } else if (c == '"') {
                entreComillas = true;
            } else if (c == ',') {
                actual.add(celda.toString());
                celda.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                actual.add(celda.toString());
                celda.setLength(0);
                filas.add(actual);
                actual = new ArrayList<>();
            } else {
                celda.append(c);
            }
        }
        if (entreComillas) {
            throw new PlanillaInvalida("Una celda abre comillas y no las cierra.");
        }
        if (celda.length() > 0 || !actual.isEmpty()) {
            actual.add(celda.toString());
            filas.add(actual);
        }
        return filas;
    }

    static List<List<String>> leerXlsx(byte[] datos) {
        if (TipoRealDeArchivo.de(datos).filter(TipoRealDeArchivo.ZIP::equals).isEmpty()) {
            throw new PlanillaInvalida("El archivo no es un XLSX.");
        }
        byte[] compartidas = null;
        byte[] hoja = null;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(datos))) {
            long total = 0;
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if ("xl/sharedStrings.xml".equals(e.getName()) || "xl/worksheets/sheet1.xml".equals(e.getName())) {
                    byte[] contenido = leerAcotado(zip, XML_MAXIMO - total);
                    total += contenido.length;
                    if (e.getName().endsWith("sharedStrings.xml")) {
                        compartidas = contenido;
                    } else {
                        hoja = contenido;
                    }
                }
            }
        } catch (IOException e) {
            throw new PlanillaInvalida("El XLSX no se puede leer.");
        }
        if (hoja == null) {
            throw new PlanillaInvalida("El XLSX no tiene hoja.");
        }
        try {
            List<String> textos = compartidas == null ? List.of() : cadenasCompartidas(compartidas);
            return celdas(hoja, textos);
        } catch (XMLStreamException | RuntimeException ilegible) {
            if (ilegible instanceof PlanillaInvalida p) {
                throw p;
            }
            throw new PlanillaInvalida("El XLSX no se puede leer.");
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

    private static List<List<String>> celdas(byte[] xml, List<String> compartidas) throws XMLStreamException {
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
                        if (filaActual > FILAS_MAXIMAS + 50) {
                            throw new PlanillaInvalida("La planilla tiene mas de " + FILAS_MAXIMAS + " filas.");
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
                    texto = i >= 0 && i < compartidas.size() ? compartidas.get(i) : "";
                }
                int columna = ref == null
                        ? porFila.computeIfAbsent(filaActual, k -> new TreeMap<>())
                                .size()
                        : columna(ref);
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

    /** "C12" → 2. */
    static int columna(String ref) {
        int n = 0;
        for (char c : ref.toCharArray()) {
            if (c < 'A' || c > 'Z') {
                break;
            }
            n = n * 26 + (c - 'A' + 1);
        }
        return n - 1;
    }

    private static XMLStreamReader lector(byte[] xml) throws XMLStreamException {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return f.createXMLStreamReader(new ByteArrayInputStream(xml));
    }

    /** Lee una entrada del ZIP sin pasar de {@code maximo} bytes descomprimidos (bomba ZIP → planilla invalida). */
    public static byte[] leerAcotado(InputStream in, long maximo) throws IOException {
        var salida = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long leidos = 0;
        for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
            leidos += n;
            if (leidos > maximo) {
                throw new PlanillaInvalida("El archivo descomprimido es demasiado grande.");
            }
            salida.write(buffer, 0, n);
        }
        return salida.toByteArray();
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

    private static String citar(String s) {
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    /** Lo que la planilla tiene, por columna: para el mapeo a {@code FilaDeImportacion.datos}. */
    public static Map<String, String> soloColumnas(Map<String, String> datos) {
        Map<String, String> salida = new LinkedHashMap<>();
        for (String c : COLUMNAS) {
            salida.put(c, datos.get(c));
        }
        return salida;
    }
}
