package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Un numero de alarma quiere decir UNA cosa. Dos ramas tomaron el mismo para dos alarmas distintas: una real y una de
 * prueba, y la real iba a salir por correo diciendo «es una prueba, no paso nada».
 *
 * <p>El nombre lo fija la regla ({@code despliegue/alertas/reglas.yml}) y, si no tiene regla, su procedimiento
 * ({@code docs/operacion/alarmas/ALR-NN-nombre.md}). El codigo que le da un sentido propio a un numero lo hace con una
 * constante, y el nombre de esa constante tiene que estar en el de la alarma.
 */
class AlarmasConUnSoloNombreContratoTest {

    private static final Pattern GUIA = Pattern.compile("(ALR-\\d+)-(.+)\\.md");
    private static final Pattern CONSTANTE = Pattern.compile("String\\s+(\\w+)\\s*=\\s*\"(ALR-\\d+)\"");

    private static Path raiz;

    @BeforeAll
    static void ubicar() {
        raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isRegularFile(raiz.resolve("despliegue/alertas/reglas.yml"))) {
            raiz = raiz.getParent();
        }
        assertThat(raiz).as("la raiz del repositorio").isNotNull();
    }

    @Test
    @DisplayName("rechaza: ningun numero de alarma tiene dos nombres entre las reglas, los procedimientos y el codigo")
    void unNumeroUnNombre() throws IOException {
        Map<String, String> reglas = deLasReglas();
        List<String> guias = nombres(raiz.resolve("docs/operacion/alarmas"));
        Map<String, String> codigo = delCodigo();
        assertThat(reglas).as("las reglas de alarma").isNotEmpty();
        assertThat(guias).as("los procedimientos").isNotEmpty();

        assertThat(contradicciones(reglas, guias, codigo)).isEmpty();
    }

    @Test
    @DisplayName(
            "el control ve los tres choques: dos procedimientos, procedimiento contra regla, y codigo contra regla")
    void elControlVeLosChoques() {
        Map<String, String> reglas = Map.of("ALR-41", "aprobada_sin_activar");

        assertThat(contradicciones(reglas, List.of("ALR-41-aprobada-sin-activar.md"), Map.of()))
                .isEmpty();
        assertThat(contradicciones(reglas, List.of("ALR-41-aprobada-sin-activar.md", "ALR-41-prueba.md"), Map.of()))
                .hasSize(1);
        assertThat(contradicciones(Map.of(), List.of("ALR-41-una.md", "ALR-41-otra.md"), Map.of()))
                .hasSize(1);
        assertThat(contradicciones(reglas, List.of(), Map.of("AvisoDeAlarmas.PRUEBA", "ALR-41")))
                .singleElement()
                .asString()
                .contains("AvisoDeAlarmas.PRUEBA", "aprobada_sin_activar");
        assertThat(contradicciones(Map.of(), List.of("ALR-43-prueba-a-pedido.md"), Map.of("Aviso.PRUEBA", "ALR-43")))
                .isEmpty();
        assertThat(contradicciones(Map.of(), List.of(), Map.of("Aviso.PRUEBA", "ALR-43")))
                .as("un numero que nadie declaro")
                .hasSize(1);
    }

    private static List<String> contradicciones(
            Map<String, String> reglas, List<String> guias, Map<String, String> codigo) {
        List<String> faltas = new ArrayList<>();
        Map<String, String> declaradas = new TreeMap<>(reglas);
        for (String guia : guias) {
            var m = GUIA.matcher(guia);
            if (!m.matches()) {
                continue;
            }
            String nombre = m.group(2).replace('-', '_');
            String previo = declaradas.putIfAbsent(m.group(1), nombre);
            if (previo != null && !previo.equals(nombre)) {
                faltas.add(m.group(1) + " es «" + previo + "» y tambien el procedimiento " + guia);
            }
        }
        codigo.forEach((constante, id) -> {
            String nombre = declaradas.get(id);
            String sentido = constante.substring(constante.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            if (nombre == null) {
                faltas.add(constante + " usa " + id + ", que no tiene regla ni procedimiento");
            } else if (!nombre.contains(sentido)) {
                faltas.add(constante + " usa " + id + ", que es «" + nombre + "»");
            }
        });
        return faltas;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> deLasReglas() throws IOException {
        Map<String, Object> config = new Yaml().load(Files.readString(raiz.resolve("despliegue/alertas/reglas.yml")));
        Map<String, String> salida = new TreeMap<>();
        for (Map<String, Object> regla : (List<Map<String, Object>>) config.get("reglas")) {
            salida.put((String) regla.get("id"), (String) regla.get("nombre"));
        }
        return salida;
    }

    private static List<String> nombres(Path carpeta) throws IOException {
        try (var archivos = Files.list(carpeta)) {
            return archivos.map(a -> a.getFileName().toString()).sorted().toList();
        }
    }

    private static Map<String, String> delCodigo() throws IOException {
        Map<String, String> salida = new TreeMap<>();
        for (String carpeta : List.of("servicios", "plataforma")) {
            try (var archivos = Files.walk(raiz.resolve(carpeta))) {
                for (Path a : new TreeSet<>(archivos.filter(f -> f.toString().endsWith(".java")
                                && f.toString().replace('\\', '/').contains("/src/main/java/"))
                        .toList())) {
                    var m = CONSTANTE.matcher(Files.readString(a));
                    while (m.find()) {
                        String clase = a.getFileName().toString().replace(".java", "");
                        salida.put(clase + "." + m.group(1), m.group(2));
                    }
                }
            }
        }
        return salida;
    }
}
