package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Barrido 13: juntando los catorce contratos, ningun prefijo de ruta aparece en dos
 * servicios.
 *
 * <p>No se puede evaluar dentro de un servicio: ninguno ve las rutas de los otros.
 * Con un solo proceso chocaban al arrancar; partido el despliegue, **nadie se entera**
 * hasta que el gateway enruta mal — y para entonces el usuario ya vio la respuesta de
 * otro servicio.
 */
class PrefijoSinDosDuenosContratoTest {

    private static final Pattern ENTRADA = Pattern.compile("\"([a-z_]+)\":\\s*\\[([^\\]]*)\\]", Pattern.DOTALL);
    private static final Pattern RUTA = Pattern.compile("\"(/[a-zA-Z{}/-]+)\"");

    /**
     * H4.S3.M4: hasta el corte de kyc la regla era «ningun PRIMER SEGMENTO en dos servicios». kyc es dueno de subrutas
     * que viven debajo de {@code /usuarios} y {@code /identidad} de identidad, con la MISMA ruta publica (98.1.3), y
     * Kong manda cada peticion al prefijo MAS ESPECIFICO ({@code generar_gateway.py}). La ambiguedad que este barrido
     * existe para impedir sigue prohibida, ahora medida como la mide el gateway: cada ruta de cada contrato tiene UN
     * dueno —el servicio del prefijo mas largo que la cubre— y ese dueno es el servicio del contrato. Si no, el gateway
     * la mandaria a otro servicio.
     */
    @Test
    @DisplayName("Cada ruta de cada contrato la enruta el prefijo mas especifico a su propio servicio")
    void ningunPrefijoConDosDuenos() {
        Map<String, List<String>> prefijos = prefijosDelModelo();
        List<String> malEnrutadas = new ArrayList<>();
        for (Path contrato : contratos()) {
            String servicio =
                    contrato.getFileName().toString().replace(".yaml", "").replace("-", "_");
            for (String ruta : rutasDe(contrato)) {
                String dueno = duenoDe(ruta, prefijos);
                if (!servicio.equals(dueno)) {
                    malEnrutadas.add("%s (contrato de %s) la enruta %s".formatted(ruta, servicio, dueno));
                }
            }
        }
        assertThat(malEnrutadas)
                .as("una ruta que el prefijo mas especifico manda a otro servicio es un enrutado ambiguo")
                .isEmpty();
    }

    @Test
    @DisplayName("Ningun prefijo exacto de scripts/modelo.py tiene dos duenos")
    void ningunPrefijoExactoRepetido() {
        Map<String, List<String>> duenos = new LinkedHashMap<>();
        prefijosDelModelo()
                .forEach((servicio, lista) -> lista.forEach(
                        p -> duenos.computeIfAbsent(p, x -> new ArrayList<>()).add(servicio)));
        assertThat(duenos.entrySet().stream()
                        .filter(e -> e.getValue().size() > 1)
                        .map(Map.Entry::getKey))
                .as("un prefijo con dos duenos es un enrutado ambiguo")
                .isEmpty();
    }

    @Test
    @DisplayName("El dueno es el prefijo mas largo: limite e invalido con un modelo sintetico")
    void elMasEspecificoGana() {
        var modelo = Map.of(
                "identidad", List.of("/usuarios", "/identidad"),
                "kyc", List.of("/usuarios/{usuarioId}/documentos"));
        assertThat(duenoDe("/usuarios/{usuarioId}/documentos", modelo)).isEqualTo("kyc");
        assertThat(duenoDe("/usuarios/{usuarioId}/kyc", modelo)).isEqualTo("identidad");
        // Limite: un parametro con otro nombre en el mismo lugar es la misma ruta para el gateway.
        assertThat(duenoDe("/usuarios/{id}/documentos/extra", modelo)).isEqualTo("kyc");
        // Invalido: un segmento que no es parametro no se confunde con uno que si.
        assertThat(duenoDe("/usuarios/yo/documentosx", modelo)).isEqualTo("identidad");
        assertThat(duenoDe("/nadie", modelo)).isNull();
    }

    static String duenoDe(String ruta, Map<String, List<String>> prefijos) {
        String dueno = null;
        int largo = -1;
        for (var e : prefijos.entrySet()) {
            for (String p : e.getValue()) {
                if (cubre(p, ruta) && p.split("/").length > largo) {
                    largo = p.split("/").length;
                    dueno = e.getKey();
                }
            }
        }
        return dueno;
    }

    /** Como Kong: segmento a segmento, y un {@code {parametro}} del prefijo vale por cualquier segmento. */
    private static boolean cubre(String prefijo, String ruta) {
        String[] p = prefijo.split("/");
        String[] r = ruta.split("/");
        if (r.length < p.length) {
            return false;
        }
        for (int i = 0; i < p.length; i++) {
            boolean parametro = p[i].startsWith("{") || r[i].startsWith("{");
            if (!parametro && !p[i].equals(r[i])) {
                return false;
            }
        }
        return true;
    }

    private Map<String, List<String>> prefijosDelModelo() {
        String fuente = leer(raiz().resolve("scripts/modelo.py"));
        int inicio = fuente.indexOf("PREFIJOS = {");
        int fin = fuente.indexOf("\n}", inicio);
        Map<String, List<String>> prefijos = new LinkedHashMap<>();
        Matcher entrada = ENTRADA.matcher(fuente.substring(inicio, fin));
        while (entrada.find()) {
            List<String> rutas = new ArrayList<>();
            Matcher ruta = RUTA.matcher(entrada.group(2));
            while (ruta.find()) {
                rutas.add(ruta.group(1));
            }
            prefijos.put(entrada.group(1), rutas);
        }
        return prefijos;
    }

    @SuppressWarnings("unchecked")
    private List<String> rutasDe(Path contrato) {
        Map<String, Object> documento = new Yaml().load(leer(contrato));
        Object rutas = documento.get("paths");
        return rutas instanceof Map ? List.copyOf(((Map<String, Object>) rutas).keySet()) : List.of();
    }

    private List<Path> contratos() {
        try (Stream<Path> arbol = Files.walk(raiz().resolve("servicios"))) {
            return arbol.filter(Files::isRegularFile)
                    .filter(p -> p.getParent().getFileName().toString().equals("openapi"))
                    .filter(p -> p.toString().endsWith(".yaml"))
                    // El contrato es el de `src`, no la copia que quedo en `build`.
                    // Sin este filtro, una compilacion vieja hace fallar el gate con
                    // rutas que ya no existen — o peor, lo hace pasar con las viejas.
                    .filter(p -> !p.toString().contains("/build/"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path raiz() {
        Path actual = Path.of("").toAbsolutePath();
        while (actual != null && !Files.isDirectory(actual.resolve("servicios"))) {
            actual = actual.getParent();
        }
        return actual;
    }

    private String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
