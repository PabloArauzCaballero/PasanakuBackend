package bo.aportaya.plataforma.documentos;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** PDFBox entro solo para generar (ADR-098): interpretar un PDF ajeno es otra superficie de ataque y otra decision. */
class SoloGeneraTest {

    /**
     * Lo PERMITIDO, y no lo prohibido: una lista de lo prohibido deja pasar la proxima forma de abrir un PDF. Sumar una clase
     * aca es decidir que no abre archivos.
     */
    private static final Set<String> PERMITIDAS = Set.of(
            "org.apache.pdfbox.cos.COSArray",
            "org.apache.pdfbox.cos.COSBase",
            "org.apache.pdfbox.cos.COSDictionary",
            "org.apache.pdfbox.cos.COSDocument",
            "org.apache.pdfbox.cos.COSInteger",
            "org.apache.pdfbox.cos.COSName",
            "org.apache.pdfbox.io.IOUtils",
            "org.apache.pdfbox.io.RandomAccessStreamCache$StreamCacheCreateFunction",
            "org.apache.pdfbox.pdmodel.PDDocument",
            "org.apache.pdfbox.pdmodel.PDDocumentCatalog",
            "org.apache.pdfbox.pdmodel.PDDocumentInformation",
            "org.apache.pdfbox.pdmodel.PDPage",
            "org.apache.pdfbox.pdmodel.PDPageContentStream",
            "org.apache.pdfbox.pdmodel.PDPageContentStream$AppendMode",
            "org.apache.pdfbox.pdmodel.common.PDNumberTreeNode",
            "org.apache.pdfbox.pdmodel.common.PDRectangle",
            "org.apache.pdfbox.pdmodel.font.PDFont",
            "org.apache.pdfbox.pdmodel.font.PDType0Font",
            "org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject",
            "org.apache.pdfbox.pdmodel.interactive.viewerpreferences.PDViewerPreferences");

    private static final String ESTRUCTURA = "org.apache.pdfbox.pdmodel.documentinterchange.";

    @Test
    @DisplayName("el código de producción usa solo las clases de PDFBox que escriben; ninguna que abra un PDF")
    void noAbrePdf() {
        var produccion = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("bo.aportaya.plataforma.documentos");
        assertThat(produccion).isNotEmpty();

        noClasses()
                .should()
                .dependOnClassesThat(describe("no estan en la lista de lo permitido", SoloGeneraTest::ajena))
                .check(produccion);
    }

    private static boolean ajena(JavaClass clase) {
        String nombre = clase.getName();
        return (nombre.startsWith("org.apache.pdfbox.") || nombre.startsWith("org.apache.fontbox."))
                && !nombre.startsWith(ESTRUCTURA)
                && !PERMITIDAS.contains(nombre);
    }

    @Test
    @DisplayName("ningún servicio que recibe archivos de la gente lleva este módulo")
    void quienRecibeArchivosNoLoLleva() throws IOException {
        try (var servicios = Files.list(Path.of("../../servicios"))) {
            var guiones = servicios
                    .map(s -> s.resolve("build.gradle.kts"))
                    .filter(Files::isRegularFile)
                    .toList();
            assertThat(guiones).isNotEmpty();
            for (Path guion : guiones) {
                String texto = Files.readString(guion);
                assertThat(texto.contains("comun-archivos") && texto.contains("comun-documentos"))
                        .as(guion.toString())
                        .isFalse();
            }
        }
    }
}
