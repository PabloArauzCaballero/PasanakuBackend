package bo.aportaya.plataforma.documentos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** PDFBox entro solo para generar (ADR-098): interpretar un PDF ajeno es otra superficie de ataque y otra decision. */
class SoloGeneraTest {

    @Test
    @DisplayName("el código de producción no usa nada de PDFBox que abra un PDF")
    void noAbrePdf() throws IOException {
        try (var fuentes = Files.walk(Path.of("src/main/java"))) {
            var archivos = fuentes.filter(p -> p.toString().endsWith(".java")).toList();
            assertThat(archivos).isNotEmpty();
            for (Path archivo : archivos) {
                assertThat(Files.readString(archivo))
                        .as(archivo.getFileName().toString())
                        .doesNotContain("pdfbox.Loader", "pdfbox.pdfparser", "Loader.loadPDF", "importPage");
            }
        }
    }
}
