package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La cuenta del almacen alcanza solo lo declarado: una carpeta nueva sin declarar daria 503 recien al subir el primer archivo. */
class CarpetasDelAlmacenTest {

    private static final Pattern CARPETA_USADA =
            Pattern.compile("(?:guardar\\(|(?i:carpeta) =)\\s*\"([a-z-]+)/", Pattern.DOTALL);
    private static final Pattern DECLARADAS = Pattern.compile("(?m)^    carpeta: ([a-z,-]+)");

    @Test
    @DisplayName("toda carpeta donde este servicio guarda esta entre las que alcanza su cuenta")
    void todasDeclaradas() throws IOException {
        var usadas = new TreeSet<String>();
        try (var fuentes = Files.walk(Path.of("src/main/java"))) {
            for (Path fuente :
                    fuentes.filter(f -> f.toString().endsWith(".java")).toList()) {
                CARPETA_USADA.matcher(Files.readString(fuente)).results().forEach(r -> usadas.add(r.group(1)));
            }
        }
        var configuracion = DECLARADAS.matcher(Files.readString(Path.of("src/main/resources/application.yml")));
        assertThat(configuracion.find()).isTrue();

        assertThat(usadas).contains("publicidad", "socios");
        assertThat(List.of(configuracion.group(1).split(","))).containsAll(usadas);
    }
}
