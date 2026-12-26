package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 127 · el servidor contesta antes de que la app o la puerta de entrada corten. Los dos plazos se leen de su archivo. */
class PlazosDeSubidaTest {

    /** Lo que queda para mirar el permiso, limpiar la foto y responder. */
    private static final Duration MARGEN = Duration.ofSeconds(2);

    private static final Duration DE_LA_SUBIDA = PlazosDeSubida.ESPERA_DE_LUGAR.plus(PlazosDeSubida.GUARDADO);

    @Test
    @DisplayName("limite: esperar lugar mas guardar termina antes de que la app corte")
    void antesQueLaApp() throws IOException {
        long segundos =
                leer("apps/movil/lib/dominio/cliente.dart", "receiveTimeout: const Duration\\(seconds: (\\d+)\\)");
        assertThat(DE_LA_SUBIDA.plus(MARGEN)).isLessThan(Duration.ofSeconds(segundos));
    }

    @Test
    @DisplayName("limite: esperar lugar mas guardar termina antes de que la puerta de entrada corte")
    void antesQueLaPuerta() throws IOException {
        long milis = leer("scripts/generar_gateway.py", "\"read_timeout\":.* else (\\d+)");
        assertThat(DE_LA_SUBIDA.plus(MARGEN)).isLessThan(Duration.ofMillis(milis));
    }

    private static long leer(String archivo, String patron) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.exists(raiz.resolve("settings.gradle.kts"))) {
            raiz = raiz.getParent();
        }
        var hallado = Pattern.compile(patron).matcher(Files.readString(raiz.resolve(archivo)));
        assertThat(hallado.find()).as("%s ya no declara su plazo asi", archivo).isTrue();
        return Long.parseLong(hallado.group(1));
    }
}
