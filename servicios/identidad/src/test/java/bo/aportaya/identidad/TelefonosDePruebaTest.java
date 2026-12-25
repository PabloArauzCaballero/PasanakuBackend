package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Dos fixturas con el mismo telefono dan un rojo que no es del producto: aca se comprueba que no puede pasar. */
class TelefonosDePruebaTest {

    @Test
    @DisplayName(
            "Dados muchos hilos a la vez · Cuando piden telefonos · Entonces ninguno se repite y todos son validos")
    void noSeRepiten() {
        var vistos = ConcurrentHashMap.<String>newKeySet();

        IntStream.range(0, 5_000).parallel().forEach(i -> vistos.add(TelefonosDePrueba.unico()));

        assertThat(vistos).hasSize(5_000).allMatch(t -> t.matches("\\+591[67]\\d{7}"));
    }

    @Test
    @DisplayName("Dado el prefijo reservado · Cuando se leen las pruebas de identidad · Entonces nadie mas lo escribe")
    void elPrefijoEsSoloDelGenerador() throws IOException {
        Path pruebas = Path.of("src/test/java").toAbsolutePath();
        assertThat(pruebas).isDirectory();
        String reservado = '"' + TelefonosDePrueba.PREFIJO;

        try (var archivos = Files.walk(pruebas)) {
            var intrusos = archivos.filter(a -> a.toString().endsWith(".java"))
                    .filter(a -> !a.endsWith("TelefonosDePrueba.java"))
                    .filter(a -> leer(a).contains(reservado))
                    .map(a -> a.getFileName().toString())
                    .toList();

            assertThat(intrusos).as("usan el prefijo reservado").isEmpty();
        }
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
