package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Las metricas van al {@code MeterRegistry} que inyecta Spring, nunca al registro global de Micrometer: ese lo comparten
 * todos los contextos del proceso, y uno que no termino de arrancar deja ahi un registro que lanza al contar.
 */
class MetricasPorInstanciaBarridoTest {

    @Test
    @DisplayName("rechaza: contar en el registro global de Micrometer")
    void nadieUsaElRegistroGlobal() throws IOException {
        Path raiz = MapaDeSeguridad.delRepositorio().raiz();
        for (String carpeta : List.of("servicios", "plataforma")) {
            try (Stream<Path> todos = Files.walk(raiz.resolve(carpeta))) {
                assertThat(todos.filter(p -> p.toString().endsWith(".java"))
                                .filter(p -> p.toString().contains("/src/main/java/"))
                                .filter(p -> texto(p).contains("io.micrometer.core.instrument.Metrics"))
                                .map(p -> raiz.relativize(p).toString()))
                        .as("inyecta MeterRegistry en vez de usar Metrics")
                        .isEmpty();
            }
        }
    }

    private static String texto(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
