package bo.aportaya.publicidad.socios.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CU-144 · la planilla del catalogo: las columnas del contrato (en su orden), la plantilla y el lector, en CSV (RFC 4180,
 * UTF-8, comas o punto y coma, comillas dobles) y XLSX (OOXML: la primera hoja, celdas compartidas o en linea). Sin dependencias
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

    /** El dia 0 de las fechas de Excel (con el 29/02/1900 que Excel cuenta: por eso 30/12 y no 31/12). */
    private static final LocalDate EPOCA_DE_EXCEL = LocalDate.of(1899, 12, 30);

    private PlanillaDeCatalogo() {}

    /** La planilla no sigue la plantilla (formato, encabezados o mas de 500 filas): 422 AP-CU144-01 arriba. */
    public static class PlanillaInvalida extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final boolean porCodificacion;

        public PlanillaInvalida(String mensaje) {
            this(mensaje, false);
        }

        PlanillaInvalida(String mensaje, boolean porCodificacion) {
            super(mensaje);
            this.porCodificacion = porCodificacion;
        }

        /** Se arregla guardando el archivo de otra forma, no tocando los encabezados: la pantalla lo dice distinto. */
        public boolean porCodificacion() {
            return porCodificacion;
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
        List<List<String>> crudas =
                "XLSX".equals(formato) ? LibroXlsx.leer(datos, PlanillaDeCatalogo::numerica) : leerCsv(datos);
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
        String texto = utf8Estricto(datos);
        if (texto.startsWith("﻿")) {
            texto = texto.substring(1);
        }
        char separador = separadorDe(texto);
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
            } else if (c == separador) {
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
        int precio = COLUMNAS.indexOf("precio");
        filas.stream()
                .skip(1)
                .filter(f -> f.size() > precio)
                .forEach(f -> f.set(precio, precio(f.get(precio), separador)));
        return filas;
    }

    /**
     * Una planilla guarda 45.50 como 45.5 y 1240.00 como 1240: se completan los centavos, igual que en el XLSX. Con punto y
     * coma el decimal puede venir con coma (45,5). Lo que no sea exactamente eso queda como vino y el validador lo marca: un
     * separador de miles («1.240» o «1.240,00») nunca se adivina.
     */
    private static String precio(String valor, char separador) {
        String v = valor.trim();
        if (separador == ';' && v.matches("\\d{1,12},\\d{1,2}")) {
            v = v.replace(',', '.');
        }
        return v.matches("\\d{1,12}(\\.\\d{1,2})?")
                ? new BigDecimal(v).setScale(2, RoundingMode.UNNECESSARY).toPlainString()
                : valor;
    }

    /** Excel en espanol guarda con punto y coma: lo dice el encabezado, donde ningun nombre lleva coma ni punto y coma. */
    private static char separadorDe(String texto) {
        String encabezado = texto.lines().findFirst().orElse("");
        return encabezado.indexOf(';') >= 0 && encabezado.indexOf(',') < 0 ? ';' : ',';
    }

    /**
     * El CSV es UTF-8 (la plantilla lo es): bytes que no lo son (Windows-1252) son 422, no texto con U+FFFD; y un caracter
     * de control fuera de tabulador y salto de linea (NUL, por ejemplo) en CUALQUIER parte del archivo, no solo en los
     * primeros 4096 bytes, tambien es 422 y nunca llega a la base (R0-641 #7).
     */
    static String utf8Estricto(byte[] datos) {
        String texto;
        try {
            texto = StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(datos))
                    .toString();
        } catch (CharacterCodingException noEsUtf8) {
            throw new PlanillaInvalida("El CSV no esta en UTF-8.", true);
        }
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if ((c < 0x20 && c != '\t' && c != '\n' && c != '\r') || c == 0x7F) {
                throw new PlanillaInvalida("El CSV tiene caracteres de control.");
            }
        }
        return texto;
    }

    /**
     * Una celda numerica de un XLSX hecho con Excel (R0-641 #11). Precio: con hasta dos decimales se escribe con dos
     * ({@code 45} → {@code 45.00}); con mas, queda como vino y el validador la marca FORMATO (nunca se redondea plata).
     * Fecha: el numero de serie de Excel (dias desde 1899-12-30) → AAAA-MM-DD. El resto: el numero sin ceros de mas.
     */
    static String numerica(int columna, String valor) {
        BigDecimal n;
        try {
            n = new BigDecimal(valor);
        } catch (NumberFormatException noEsNumero) {
            return valor;
        }
        String nombre = columna >= 0 && columna < COLUMNAS.size() ? COLUMNAS.get(columna) : "";
        if ("precio".equals(nombre)) {
            return n.stripTrailingZeros().scale() <= 2
                    ? n.setScale(2, RoundingMode.UNNECESSARY).toPlainString()
                    : valor;
        }
        if ("vigenteHasta".equals(nombre)) {
            if (n.stripTrailingZeros().scale() > 0 || n.signum() <= 0) {
                return valor;
            }
            try {
                return EPOCA_DE_EXCEL.plusDays(n.longValueExact()).toString();
            } catch (ArithmeticException | DateTimeException fueraDeCalendario) {
                return valor; // no es una fecha: el validador la marca FORMATO
            }
        }
        return n.stripTrailingZeros().scale() <= 0
                ? n.toBigInteger().toString()
                : n.stripTrailingZeros().toPlainString();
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
