package bo.aportaya.publicidad.socios.dominio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    private PlanillaDeCatalogo() {}

    /** La planilla no sigue la plantilla (formato, encabezados o mas de 500 filas): 422 AP-CU144-01 arriba. */
    public static class PlanillaInvalida extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public PlanillaInvalida(String mensaje) {
            super(mensaje);
        }
    }

    // ------------------------------------------------------------------ plantilla

    /** La plantilla XLSX: ver {@link LibroXlsx}. */
    public static byte[] plantillaXlsx() {
        return LibroXlsx.plantilla(COLUMNAS, EJEMPLO);
    }

    public static byte[] plantillaCsv() {
        String cabecera = String.join(",", COLUMNAS);
        String ejemplo = "# "
                + String.join(
                        ",", EJEMPLO.stream().map(PlanillaDeCatalogo::citar).toList());
        return ("﻿" + cabecera + "\r\n" + ejemplo + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ lector

    /** Las filas de datos (sin encabezado ni comentarios), cada una columna → texto; vacio = null. */
    public static List<Map<String, String>> leer(byte[] datos, String formato) {
        List<List<String>> crudas = "XLSX".equals(formato) ? LibroXlsx.leer(datos) : leerCsv(datos);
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
