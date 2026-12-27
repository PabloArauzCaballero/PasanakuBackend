package bo.aportaya.plataforma.pruebas.seguridad;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.yaml.snakeyaml.Yaml;

/** {@code despliegue/alertas/reglas.yml}, leido una vez para los contratos de las alarmas. */
final class ReglasDeAlarma {

    static final Path RAIZ = raizDelRepo();
    static final Map<String, Object> CONFIG = leer();

    private ReglasDeAlarma() {}

    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> todas() {
        return (List<Map<String, Object>>) CONFIG.get("reglas");
    }

    /** Las reglas de una fuente; sin {@code fuente} es SQL contra la base. */
    static List<Map<String, Object>> de(String fuente) {
        return todas().stream()
                .filter(r -> Objects.equals(r.get("fuente"), fuente))
                .toList();
    }

    private static Path raizDelRepo() {
        Path carpeta = Path.of("").toAbsolutePath();
        while (carpeta != null && !Files.isDirectory(carpeta.resolve("servicios"))) {
            carpeta = carpeta.getParent();
        }
        return Objects.requireNonNull(carpeta, "no se encontro la raiz del repositorio");
    }

    private static Map<String, Object> leer() {
        try {
            return new Yaml().load(Files.readString(RAIZ.resolve("despliegue/alertas/reglas.yml")));
        } catch (IOException noSeLee) {
            throw new java.io.UncheckedIOException(noSeLee);
        }
    }
}
