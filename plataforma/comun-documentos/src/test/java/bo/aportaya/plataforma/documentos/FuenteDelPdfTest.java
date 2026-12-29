package bo.aportaya.plataforma.documentos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que el PDF hace con lo que su fuente no dibuja. */
class FuenteDelPdfTest {

    @Test
    @DisplayName("un concepto que la fuente no dibuja se quita sin dejar «:» colgando; el cirílico se conserva")
    void otroAlfabeto() throws IOException {
        try (var pdf = new PDDocument()) {
            var fuente = new FuenteDelPdf(pdf);

            assertThat(fuente.limpiar("Transferencia enviada: \u5348\u9910")).isEqualTo("Transferencia enviada");
            assertThat(fuente.limpiar("Transferencia enviada: \u041e\u0431\u0435\u0434"))
                    .isEqualTo("Transferencia enviada: \u041e\u0431\u0435\u0434");
            assertThat(fuente.limpiar("Titular:"))
                    .as("un «:» escrito se respeta")
                    .isEqualTo("Titular:");
        }
    }
}
