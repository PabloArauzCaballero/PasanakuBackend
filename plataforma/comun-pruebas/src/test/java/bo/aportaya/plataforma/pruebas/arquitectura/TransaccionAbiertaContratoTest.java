package bo.aportaya.plataforma.pruebas.arquitectura;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La regla sobre un servicio en miniatura, y que ningun servicio de verdad se quede sin ella. */
class TransaccionAbiertaContratoTest {

    private static final Path RAIZ = Path.of("../..").toAbsolutePath().normalize();
    private static final String LA_REGLA = "TransaccionAbierta.EN_TODO_CAMINO_A_LOS_DATOS";

    @Test
    @DisplayName("senala las cuatro formas de llegar a los datos sin transaccion, y ninguna de las que la abren")
    void senalaSoloLasQueFallan() {
        var clases = new ClassFileImporter()
                .importClasses(
                        CaminosDeEjemplo.Repositorio.class,
                        CaminosDeEjemplo.Puerto.class,
                        CaminosDeEjemplo.Envoltorio.class,
                        CaminosDeEjemplo.Caso.class,
                        CaminosDeEjemplo.Ruta.class);

        assertThat(TransaccionAbierta.caminosSinTransaccion(clases).values())
                .containsExactlyInAnyOrder(
                        "Ruta.sinAbrir → Caso.sinAbrir → Repositorio.leer",
                        "Ruta.porElPuertoSinAbrir → Caso.porElPuertoSinAbrir → Repositorio.porElPuerto → Repositorio.leer",
                        "Ruta.anotadoLlamadoDesdeAdentro → Caso.anotadoLlamadoDesdeAdentro → Caso.anotado → Repositorio.leer",
                        "Ruta.conEnvoltorioQueCorreAfuera → Caso.conEnvoltorioQueCorreAfuera → Repositorio.leer");
    }

    @Test
    @DisplayName("todos los servicios aplican la regla, y el que se cree con la plantilla tambien")
    void todosLaAplican() throws IOException {
        List<String> sinLaRegla;
        try (Stream<Path> servicios = Files.list(RAIZ.resolve("servicios"))) {
            sinLaRegla = servicios
                    .filter(s -> Files.exists(s.resolve("build.gradle.kts")))
                    .filter(s -> !laAplica(s.resolve("src/test/java")))
                    .map(s -> s.getFileName().toString())
                    .toList();
        }
        assertThat(sinLaRegla).as("servicios sin " + LA_REGLA).isEmpty();
        assertThat(Files.readString(RAIZ.resolve("scripts/nuevo_servicio.py"))).contains(LA_REGLA);
    }

    private static boolean laAplica(Path pruebas) {
        try (Stream<Path> archivos = Files.walk(pruebas)) {
            return archivos.filter(a -> a.endsWith("ArquitecturaTest.java")).anyMatch(a -> {
                try {
                    return Files.readString(a).contains(LA_REGLA);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
