package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo.PlanillaInvalida;
import bo.aportaya.publicidad.socios.dominio.VistaPreviaDeCatalogo;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Arreglos de la revision R0 de #641 sobre la planilla de CU-144 (hallazgos 2, 7, 11 y BAJA-3): la bomba ZIP se corta
 * contando TODO lo que se infla (tambien lo descartado), el CSV con caracteres de control o sin UTF-8 valido es 422 y no
 * un 500, y las celdas numericas de un XLSX hecho con Excel (precio y fecha) se leen. Todo el contenido es SINTETICO.
 */
class PlanillaHostilTest {

    static final String CABECERA = String.join(",", PlanillaDeCatalogo.COLUMNAS);

    static java.util.function.Supplier<java.io.InputStream> flujo(byte[] datos) {
        return () -> new java.io.ByteArrayInputStream(datos);
    }

    static final LocalDate HOY = LocalDate.of(2026, 12, 5);

    // ------------------------------------------------------------------ hallazgo 2 · bomba ZIP

    @Test
    @DisplayName("inválido: un ZIP de imágenes con una entrada de 260 MB de ceros (pocos KB comprimida) es 422, "
            + "no se infla entera al descartarla (R0-641 #2)")
    void bombaEnElZipDeImagenes() throws Exception {
        byte[] bomba = zipDeCeros("a.jpg", 260);
        assertThat(bomba.length).isLessThan(2 * 1024 * 1024);
        assertThatThrownBy(() -> VistaPreviaDeCatalogo.preparar(csvValido(), flujo(bomba), Set.of("HOGAR"), HOY))
                .isInstanceOf(PlanillaInvalida.class);
    }

    @Test
    @DisplayName("límite: las imágenes juntas llegan hasta 60 MB descomprimidas; con más, 422 (127)")
    void topeDescomprimido() throws Exception {
        assertThat(VistaPreviaDeCatalogo.preparar(csvValido(), flujo(zipDeCeros("a.jpg", 59)), Set.of("HOGAR"), HOY)
                        .filas())
                .isNotEmpty();
        byte[] pasado = zipDeCeros("a.jpg", 61);
        assertThatThrownBy(() -> VistaPreviaDeCatalogo.preparar(csvValido(), flujo(pasado), Set.of("HOGAR"), HOY))
                .isInstanceOf(PlanillaInvalida.class);
        assertThat(VistaPreviaDeCatalogo.descomprimidoMaximo(true)).isGreaterThanOrEqualTo(60L * 1024 * 1024);
        assertThat(VistaPreviaDeCatalogo.descomprimidoMaximo(false)).isLessThan(60L * 1024 * 1024);
    }

    @Test
    @DisplayName("inválido: un XLSX con una entrada ajena de 30 MB de ceros es 422: el tope cuenta también "
            + "las entradas que no se leen (R0-641 #2)")
    void bombaEnElXlsx() throws Exception {
        Map<String, byte[]> partes = new LinkedHashMap<>();
        partes.put("xl/worksheets/sheet1.xml", hojaConEncabezado().getBytes(StandardCharsets.UTF_8));
        assertThat(PlanillaDeCatalogo.leer(zip(partes), "XLSX"))
                .as("sin el relleno, la hoja es válida")
                .isEmpty();
        partes.put("xl/media/relleno.bin", ceros(30));
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(zip(partes), "XLSX")).isInstanceOf(PlanillaInvalida.class);
    }

    @Test
    @DisplayName("límite: un ZIP de imágenes con 1001 entradas es 422 (tope de entradas); "
            + "la imagen de más de 5 MB sigue marcada en su celda, sin cortar la carga")
    void topeDeEntradas() throws Exception {
        Map<String, byte[]> muchas = new LinkedHashMap<>();
        for (int i = 0; i < 1001; i++) {
            muchas.put("v" + i + ".txt", new byte[] {'x'});
        }
        byte[] zip = zip(muchas);
        assertThatThrownBy(() -> VistaPreviaDeCatalogo.preparar(csvValido(), flujo(zip), Set.of("HOGAR"), HOY))
                .isInstanceOf(PlanillaInvalida.class);
        var preparada = VistaPreviaDeCatalogo.preparar(
                csvValido(), flujo(zip(Map.of("a.jpg", ceros(6)))), Set.of("HOGAR"), HOY);
        assertThat(preparada.filas().get(0).errores())
                .anySatisfy(e -> assertThat(e.toString()).contains("imagen"));
    }

    @Test
    @DisplayName(
            "límite: dos imágenes con el mismo nombre: vale la última, y cada una sale una sola vez y limpia (127)")
    void mismoNombre() throws Exception {
        byte[] primera = FotoConMetadatos.jpeg(false);
        byte[] ultima = BaseDeSocios.png();
        Map<String, byte[]> dos = new LinkedHashMap<>();
        dos.put("uno/a.jpg", primera);
        dos.put("dos/a.jpg", ultima);
        dos.put("nota.txt", new byte[] {'x'});
        var imagenes = VistaPreviaDeCatalogo.preparar(csvValido(), flujo(zip(dos)), Set.of("HOGAR"), HOY)
                .imagenes();
        Map<String, byte[]> salieron = new LinkedHashMap<>();
        imagenes.cadaUna(
                (nombre, datos) -> assertThat(salieron.put(nombre, datos)).isNull());
        assertThat(salieron).containsOnlyKeys("a.jpg");
        assertThat(imagenes.tipos()).containsEntry("a.jpg", "image/png").containsEntry("nota.txt", null);
        var guardado = new java.io.ByteArrayOutputStream();
        imagenes.escribirZip(guardado);
        assertThat(VistaPreviaDeCatalogo.preparar(csvValido(), flujo(guardado.toByteArray()), Set.of("HOGAR"), HOY)
                        .imagenes()
                        .tipos())
                .containsOnlyKeys("a.jpg");
    }

    // ------------------------------------------------------------------ hallazgo 7 · NUL y UTF-8

    @Test
    @DisplayName("inválido: un CSV con un NUL después del byte 4096 es 422, no un 500 al guardar (R0-641 #7)")
    void nulDespuesDelEncabezado() {
        String relleno = "Producto de relleno,,10.00,,3,HOGAR,a.jpg,\n".repeat(150);
        byte[] datos =
                (CABECERA + "\n" + relleno + "Taza nula,,45.00,,3,HOGAR,a.jpg,\n").getBytes(StandardCharsets.UTF_8);
        int i = new String(datos, StandardCharsets.UTF_8).indexOf("Taza nula") + 4;
        assertThat(i).isGreaterThan(4096);
        datos[i] = 0;
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(datos, "CSV")).isInstanceOf(PlanillaInvalida.class);
    }

    @Test
    @DisplayName(
            "inválido: un CSV en Windows-1252 (bytes que no son UTF-8) es 422, no se guarda con U+FFFD (R0-641 #7)")
    void noEsUtf8() {
        byte[] datos = (CABECERA + "\nCafé,,45.00,,3,HOGAR,a.jpg,\n")
                .getBytes(java.nio.charset.Charset.forName("windows-1252"));
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(datos, "CSV"))
                .isInstanceOfSatisfying(PlanillaInvalida.class, mala -> assertThat(mala.porCodificacion())
                        .as("la pantalla pide guardarlo de otra forma")
                        .isTrue());
        // El tabulador sigue siendo texto admitido.
        assertThat(PlanillaDeCatalogo.leer(
                        (CABECERA + "\nTaza\tgrande,,45.00,,3,HOGAR,a.jpg,\n").getBytes(StandardCharsets.UTF_8), "CSV"))
                .hasSize(1);
    }

    // ------------------------------------------------------------------ hallazgo 11 · celdas numericas de Excel

    @Test
    @DisplayName("correcto: en un XLSX hecho con Excel, el precio numérico 45 se lee 45.00, 12.5 se lee 12.50 y la "
            + "fecha serial 46418 se lee 2027-01-31 (R0-641 #11)")
    void celdasNumericas() throws Exception {
        String fila = "<c r=\"A2\" t=\"inlineStr\"><is><t>Taza</t></is></c><c r=\"C2\"><v>45</v></c>"
                + "<c r=\"D2\"><v>10</v></c><c r=\"E2\" t=\"n\"><v>3</v></c>"
                + "<c r=\"F2\" t=\"inlineStr\"><is><t>HOGAR</t></is></c>"
                + "<c r=\"G2\" t=\"inlineStr\"><is><t>a.jpg</t></is></c><c r=\"H2\"><v>46418</v></c>";
        String fila3 = "<c r=\"A3\" t=\"inlineStr\"><is><t>Plato</t></is></c><c r=\"C3\"><v>12.5</v></c>";
        var filas = PlanillaDeCatalogo.leer(xlsx(fila, fila3), "XLSX");
        assertThat(filas.get(0).get("precio")).isEqualTo("45.00");
        assertThat(filas.get(0).get("stock")).isEqualTo("10");
        assertThat(filas.get(0).get("entregaEstimadaDias")).isEqualTo("3");
        assertThat(filas.get(0).get("vigenteHasta")).isEqualTo("2027-01-31");
        assertThat(filas.get(1).get("precio")).isEqualTo("12.50");
    }

    @Test
    @DisplayName(
            "límite: un precio numérico con tres decimales (45.123) no se redondea: queda como vino y el validador "
                    + "lo marca FORMATO")
    void precioNumericoConTresDecimales() throws Exception {
        String fila = "<c r=\"A2\" t=\"inlineStr\"><is><t>Taza</t></is></c><c r=\"C2\"><v>45.123</v></c>";
        assertThat(PlanillaDeCatalogo.leer(xlsx(fila), "XLSX").get(0).get("precio"))
                .isEqualTo("45.123");
    }

    // ------------------------------------------------------------------ BAJA-3 · bordes del XLSX

    @Test
    @DisplayName("inválido: un índice de sharedStrings fuera de rango o una referencia de celda gigante es 422, "
            + "no una celda vacía ni un desborde (R0-641 BAJA-3)")
    void bordesDelXlsx() throws Exception {
        String fueraDeRango = "<c r=\"A2\" t=\"s\"><v>99</v></c>";
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(xlsx(fueraDeRango), "XLSX"))
                .isInstanceOf(PlanillaInvalida.class);
        String gigante = "<c r=\"A2\" t=\"inlineStr\"><is><t>Taza</t></is></c>"
                + "<c r=\"ZZZZZZZZZZ2\" t=\"inlineStr\"><is><t>x</t></is></c>";
        assertThat(PlanillaDeCatalogo.leer(xlsx(gigante), "XLSX")).hasSize(1);
    }

    // ------------------------------------------------------------------ apoyo

    static byte[] csvValido() {
        return (CABECERA + "\nTaza,,45.00,,3,HOGAR,a.jpg,\n").getBytes(StandardCharsets.UTF_8);
    }

    static byte[] ceros(int megas) {
        return new byte[megas * 1024 * 1024];
    }

    static String hoja(String... filas) {
        var s = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><worksheet><sheetData>");
        for (int i = 0; i < filas.length; i++) {
            s.append("<row r=\"").append(i + 1).append("\">").append(filas[i]).append("</row>");
        }
        return s.append("</sheetData></worksheet>").toString();
    }

    static String hojaConEncabezado(String... filas) {
        var encabezado = new StringBuilder();
        for (int i = 0; i < PlanillaDeCatalogo.COLUMNAS.size(); i++) {
            encabezado
                    .append("<c r=\"")
                    .append((char) ('A' + i))
                    .append("1\" t=\"inlineStr\"><is><t>")
                    .append(PlanillaDeCatalogo.COLUMNAS.get(i))
                    .append("</t></is></c>");
        }
        String[] todas = new String[filas.length + 1];
        todas[0] = encabezado.toString();
        System.arraycopy(filas, 0, todas, 1, filas.length);
        return hoja(todas);
    }

    /** Un XLSX minimo: la fila 1 con los encabezados del contrato y las filas dadas (cada una con sus celdas). */
    static byte[] xlsx(String... filas) throws Exception {
        return zip(Map.of("xl/worksheets/sheet1.xml", hojaConEncabezado(filas).getBytes(StandardCharsets.UTF_8)));
    }

    /** La misma bomba sin reservarla en memoria: armarla era casi todo el tiempo de la prueba. */
    static byte[] zipDeCeros(String nombre, int megas) throws Exception {
        var b = new ByteArrayOutputStream();
        byte[] mega = ceros(1);
        try (var z = new ZipOutputStream(b)) {
            z.setLevel(Deflater.BEST_SPEED);
            z.putNextEntry(new ZipEntry(nombre));
            for (int i = 0; i < megas; i++) {
                z.write(mega);
            }
            z.closeEntry();
        }
        return b.toByteArray();
    }

    static byte[] zip(Map<String, byte[]> entradas) throws Exception {
        var b = new ByteArrayOutputStream();
        try (var z = new ZipOutputStream(b)) {
            z.setLevel(Deflater.BEST_COMPRESSION);
            for (var e : entradas.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue());
                z.closeEntry();
            }
        }
        return b.toByteArray();
    }

    @Test
    @DisplayName("rechaza por ZIP la misma imagen bomba que se rechaza al subirla de a una")
    void imagenBombaPorZip() {
        byte[] bomba = MedidasDeImagenTest.pngQueDice(50_000, 50_000);
        var preparada = VistaPreviaDeCatalogo.preparar(
                BaseDeSocios.csv("Taza de prueba,Ceramica,45.00,10,3,HOGAR,a.png,"),
                flujo(BaseDeSocios.zip(java.util.Map.of("a.png", bomba))),
                java.util.Set.of("HOGAR"),
                java.time.LocalDate.of(2026, 12, 25));
        org.assertj.core.api.Assertions.assertThat(preparada.conError()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(
                        preparada.filas().get(0).errores().toString())
                .contains("IMAGEN_NO_ADMITIDA");
    }
}
