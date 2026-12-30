package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Que consultas abre {@code LECTURA_GENERAL} esta escrito en {@code seguridad/lecturas-generales.txt}.
 *
 * <p>Se niega por defecto: una ruta nueva solo entra si alguien la agrega a la lista a sabiendas de que su respuesta
 * sale sin datos personales completos. Que ninguna sea de escritura lo comprueba la sabana web de cada servicio.
 */
class LecturaGeneralContratoTest {

    private static final Pattern ANOTADA = Pattern.compile(
            "@PermisoAlternativo\\(\\{?[^)]*\"LECTURA_GENERAL\"[^)]*\\)\\s*(?:@[^\\n]*\\s*)*public [^(=]*?\\b(\\w+)\\(");

    @Test
    @DisplayName("R-SEG: las consultas que abre LECTURA_GENERAL son las de la lista, ni una mas")
    void soloLasDeLaLista() throws IOException {
        var halladas = new TreeSet<String>();
        for (Path fuente : fuentes()) {
            String texto = Files.readString(fuente, StandardCharsets.UTF_8);
            assertThat(texto)
                    .as("%s: LECTURA_GENERAL es solo una alternativa, nunca el permiso de una ruta", fuente)
                    .doesNotContain("@Permiso(\"LECTURA_GENERAL\")");
            var hallazgo = ANOTADA.matcher(texto);
            String clase = fuente.getFileName().toString().replace(".java", "");
            while (hallazgo.find()) {
                halladas.add(clase + "." + hallazgo.group(1));
            }
        }

        assertThat(halladas).containsExactlyElementsOf(lista());
    }

    private static List<String> lista() throws IOException {
        try (var entrada = LecturaGeneralContratoTest.class.getResourceAsStream("/seguridad/lecturas-generales.txt")) {
            return new String(entrada.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .filter(linea -> !linea.isBlank() && !linea.startsWith("#"))
                    .sorted()
                    .toList();
        }
    }

    private static List<Path> fuentes() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        try (var servicios = Files.list(raiz.resolve("servicios"))) {
            return servicios
                    .map(servicio -> servicio.resolve("src/main/java"))
                    .filter(Files::isDirectory)
                    .flatMap(LecturaGeneralContratoTest::javas)
                    .toList();
        }
    }

    private static java.util.stream.Stream<Path> javas(Path carpeta) {
        try (var archivos = Files.walk(carpeta)) {
            return archivos.filter(a -> a.toString().endsWith(".java")).toList().stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
