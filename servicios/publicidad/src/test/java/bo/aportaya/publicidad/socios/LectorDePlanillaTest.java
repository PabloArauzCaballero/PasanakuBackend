package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo;
import bo.aportaya.publicidad.socios.dominio.PlanillaDeCatalogo.PlanillaInvalida;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * H2.S2.M1 · la plantilla y el lector de la planilla (CU-144) en sus tres niveles: correcto (el lector lee su PROPIA
 * plantilla en CSV y XLSX con los encabezados del contrato y sin la fila de ejemplo comentada), limite (comillas,
 * BOM, celdas vacias, 500 filas exactas) e invalido (encabezados ajenos, 501 filas, binario, XLSX sin hoja, DTD/XXE).
 */
class LectorDePlanillaTest {

    static final String CABECERA = String.join(",", PlanillaDeCatalogo.COLUMNAS);

    static byte[] csv(String cuerpo) {
        return (CABECERA + "\n" + cuerpo).getBytes(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("correcto: la plantilla CSV y la XLSX se leen con los encabezados del contrato y cero filas")
    void leeSuPropiaPlantilla() {
        assertThat(PlanillaDeCatalogo.leer(PlanillaDeCatalogo.plantillaCsv(), "CSV"))
                .isEmpty();
        assertThat(PlanillaDeCatalogo.leer(PlanillaDeCatalogo.plantillaXlsx(), "XLSX"))
                .isEmpty();
        assertThat(new String(PlanillaDeCatalogo.plantillaCsv(), StandardCharsets.UTF_8))
                .contains("titulo,texto,precio,stock,entregaEstimadaDias,categoria,imagen,vigenteHasta");
    }

    @Test
    @DisplayName(
            "correcto: una fila CSV con comillas y una coma adentro conserva el texto tal cual (12,5 sigue siendo 12,5)")
    void comillas() {
        var filas = PlanillaDeCatalogo.leer(csv("Taza,\"Linda, grande\",\"12,5\",,3,hogar,a.jpg,\n"), "CSV");
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("texto")).isEqualTo("Linda, grande");
        assertThat(filas.get(0).get("precio")).isEqualTo("12,5");
        assertThat(filas.get(0).get("stock")).isNull();
    }

    @Test
    @DisplayName(
            "límite: el CSV que guarda Excel en español (punto y coma) se lee igual, y una coma en el texto no separa")
    void puntoYComa() {
        String csv = "\uFEFFtitulo;texto;precio;stock;entregaEstimadaDias;categoria;imagen;vigenteHasta\r\n"
                + "Taza;Azul, 300 ml;45.00;;3;HOGAR;a.jpg;\r\n";
        assertThat(PlanillaDeCatalogo.leer(csv.getBytes(StandardCharsets.UTF_8), "CSV"))
                .singleElement()
                .satisfies(f -> assertThat(f)
                        .containsEntry("texto", "Azul, 300 ml")
                        .containsEntry("precio", "45.00")
                        .containsEntry("imagen", "a.jpg"));
    }

    @ParameterizedTest(name = "[{0}] {1} → {2}")
    @CsvSource(
            delimiter = '|',
            value = {
                ",|45.5|45.50",
                ",|1240|1240.00",
                ",|45.50|45.50",
                ",|45.505|45.505",
                ",|1.240|1.240",
                ";|45,5|45.50",
                ";|1240|1240.00",
                ";|45.5|45.50",
                ";|1.240,00|1.240,00",
                ";|1.240|1.240",
                ";|-5|-5",
                ";|gratis|gratis"
            })
    @DisplayName("cuadre del precio de un CSV: se completan los centavos y nunca se adivina un separador de miles")
    void precioDeCsv(String separador, String escrito, String leido) {
        String csv = String.join(separador, PlanillaDeCatalogo.COLUMNAS) + "\n"
                + String.join(separador, "Taza", "", escrito, "", "3", "HOGAR", "a.jpg", "") + "\n";
        assertThat(PlanillaDeCatalogo.leer(csv.getBytes(StandardCharsets.UTF_8), "CSV"))
                .singleElement()
                .satisfies(f -> assertThat(f).containsEntry("precio", leido));
    }

    @Test
    @DisplayName("límite: 500 filas exactas entran; 501 son 422")
    void quinientas() {
        String fila = "Producto,,10.00,,3,hogar,a.jpg,\n";
        assertThat(PlanillaDeCatalogo.leer(csv(fila.repeat(500)), "CSV")).hasSize(500);
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(csv(fila.repeat(501)), "CSV"))
                .isInstanceOf(PlanillaInvalida.class);
    }

    @Test
    @DisplayName("inválido: encabezados ajenos, columnas de más, comillas sin cerrar o un binario como CSV")
    void invalidos() {
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer("nombre,precio\nA,1".getBytes(StandardCharsets.UTF_8), "CSV"))
                .isInstanceOf(PlanillaInvalida.class);
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(csv("A,,1.00,,3,hogar,a.jpg,,extra\n"), "CSV"))
                .isInstanceOf(PlanillaInvalida.class);
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(csv("\"A,,1.00\n"), "CSV"))
                .isInstanceOf(PlanillaInvalida.class);
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(BaseDeSocios.pdf(), "CSV"))
                .isInstanceOf(PlanillaInvalida.class);
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(PlanillaDeCatalogo.plantillaCsv(), "XLSX"))
                .isInstanceOf(PlanillaInvalida.class);
    }

    @Test
    @DisplayName("inválido: un XLSX sin hoja o con una DTD de entidad externa (XXE) no se lee")
    void xlsxHostil() throws Exception {
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(zip("xl/workbook.xml", "<workbook/>"), "XLSX"))
                .isInstanceOf(PlanillaInvalida.class);
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<worksheet><sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>&e;</t></is></c></row>"
                + "</sheetData></worksheet>";
        assertThatThrownBy(() -> PlanillaDeCatalogo.leer(zip("xl/worksheets/sheet1.xml", xxe), "XLSX"))
                .isInstanceOf(PlanillaInvalida.class);
    }

    static byte[] zip(String nombre, String contenido) throws Exception {
        var b = new ByteArrayOutputStream();
        try (var z = new ZipOutputStream(b)) {
            z.putNextEntry(new ZipEntry(nombre));
            z.write(contenido.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return b.toByteArray();
    }
}
