package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.yaml.snakeyaml.Yaml;

/**
 * ADR-095 · pasar una ruta de pedir un rol a pedir un permiso no cambia quien entra: la siembra le da el permiso a los
 * mismos roles que entraban antes, y a ninguno mas. Las rutas convertidas estan en {@code rutas-convertidas.txt}.
 */
class RutasConvertidasContratoTest {

    private static final Path RAIZ = MapaDeSeguridad.delRepositorio().raiz();

    private record Convertida(
            String servicio, String clase, String metodo, String permiso, Set<String> entraban, Set<String> tambien) {
        static Convertida de(String linea) {
            String[] partes = linea.split(" ");
            String[] ruta = partes[1].split("\\.");
            return new Convertida(
                    partes[0],
                    ruta[0],
                    ruta[1],
                    partes[2],
                    lista(partes[3].replace("*", "")),
                    partes.length > 4 ? lista(partes[4].substring(1)) : Set.of());
        }

        private static Set<String> lista(String texto) {
            return new TreeSet<>(List.of(texto.split(",")));
        }
    }

    @TestFactory
    @DisplayName("la matriz de cada ruta convertida da igual antes y despues")
    Stream<DynamicTest> entranLosMismos() {
        Map<String, Set<String>> concesiones = concesiones();
        return convertidas()
                .map(c -> DynamicTest.dynamicTest(c.servicio() + " " + c.metodo() + " pide " + c.permiso(), () -> {
                    assertThat(concesiones.getOrDefault(c.permiso(), Set.of()))
                            .as("roles que tienen %s en la siembra", c.permiso())
                            .isEqualTo(c.entraban());
                    Set<String> abren = new TreeSet<>(c.tambien());
                    abren.add(c.permiso());
                    assertThat(codigosDe(c)).as("codigos que abren la ruta").isEqualTo(abren);
                }));
    }

    @Test
    @DisplayName("la lista de rutas convertidas se lee y no repite ninguna")
    void laListaSeLee() {
        List<String> rutas =
                convertidas().map(c -> c.servicio() + c.clase() + c.metodo()).toList();
        assertThat(rutas).isNotEmpty().doesNotHaveDuplicates();
    }

    /** Todos los codigos que abren la ruta, tambien los de {@code @PermisoAlternativo}: uno de mas se ve. */
    private static Set<String> codigosDe(Convertida c) {
        var metodo = Pattern.compile(
                        "((?:@\\w+(?:\\([^()]*\\))?\\s+)*)public\\s+[^;{}=()]*\\b" + c.metodo() + "\\s*\\(")
                .matcher(texto(archivoDe(c)).replaceAll("(?m)^\\s*//.*$", " "));
        assertThat(metodo.find()).as("%s.%s existe", c.clase(), c.metodo()).isTrue();
        Set<String> codigos = new TreeSet<>();
        Pattern.compile("\"([A-Z_]+)\"").matcher(metodo.group(1)).results().forEach(r -> codigos.add(r.group(1)));
        return codigos;
    }

    private static Path archivoDe(Convertida c) {
        try (Stream<Path> todos =
                Files.walk(RAIZ.resolve("servicios").resolve(c.servicio()).resolve("src/main/java"))) {
            return todos.filter(p -> p.getFileName().toString().equals(c.clase() + ".java"))
                    .findFirst()
                    .orElseThrow();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Stream<Convertida> convertidas() {
        return texto(RAIZ.resolve("plataforma/comun-pruebas/src/test/resources/seguridad/rutas-convertidas.txt"))
                .lines()
                .filter(l -> !l.isBlank() && !l.startsWith("#"))
                .map(Convertida::de);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Set<String>> concesiones() {
        Map<String, Object> semilla =
                new Yaml().load(texto(RAIZ.resolve("infra/seeders/minimos/10-roles-y-permisos.json")));
        Map<String, Set<String>> porPermiso = new TreeMap<>();
        for (Object bloque : (List<Object>) semilla.get("bloques")) {
            Map<String, Object> b = (Map<String, Object>) bloque;
            if ("rol_permiso".equals(b.get("tabla"))) {
                for (Object fila : (List<Object>) b.get("filas")) {
                    Map<String, Map<String, Object>> f = (Map<String, Map<String, Object>>) fila;
                    porPermiso
                            .computeIfAbsent(String.valueOf(f.get("permiso_id").get("codigo")), k -> new TreeSet<>())
                            .add(String.valueOf(f.get("rol_id").get("codigo")));
                }
            }
        }
        return porPermiso;
    }

    private static String texto(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
