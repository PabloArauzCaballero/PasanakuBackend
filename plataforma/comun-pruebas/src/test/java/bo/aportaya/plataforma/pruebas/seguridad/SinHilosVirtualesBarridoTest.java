package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * N1 (ADR-076) · en Java 21, con 0,5 CPU hay un solo portador de hilos virtuales y quien bloquea dentro de
 * {@code synchronized} no lo suelta. Ningun servicio los vuelve a encender, ni por configuracion ni por codigo.
 * Se revisa cuando el runtime sea Java 24 o posterior (JEP 491).
 */
class SinHilosVirtualesBarridoTest {

    private static final Pattern CODIGO =
            Pattern.compile("Thread\\.ofVirtual\\(|Thread\\.startVirtualThread\\(|setVirtualThreads\\(\\s*true|"
                    + "newVirtualThreadPerTaskExecutor\\(");

    private static final Pattern PROPIEDAD =
            Pattern.compile("(?m)^[^#\\n]*threads\\.virtual\\.enabled\\s*[:=]\\s*true");

    private static final Pattern BLOQUE = Pattern.compile("(?m)^\\s+virtual:\\s*(#.*)?\\n\\s+enabled:\\s*true");

    /** Archivo -> por que todavia puede. La lista no crece sola. */
    private static final List<String> DEUDA_CONOCIDA = List.of(
            // Llamadas salientes por HttpClient (sin synchronized de por medio) en un ejecutor propio. Es de su carril.
            "servicios/notificaciones/src/main/java/bo/aportaya/notificaciones/aplicacion/LlamadaAlProveedor.java");

    @Test
    @DisplayName("ningun application.yml ni el generador encienden los hilos virtuales")
    void configuracionSinHilosVirtuales() {
        Path raiz = raiz();
        List<String> culpables = new ArrayList<>();
        for (Path archivo : archivos(raiz, List.of("servicios", "plataforma"), ".yml", "/src/main/resources/")) {
            if (enciende(leer(archivo))) {
                culpables.add(raiz.relativize(archivo).toString());
            }
        }
        if (enciende(leer(raiz.resolve("scripts/nuevo_servicio.py")))) {
            culpables.add("scripts/nuevo_servicio.py");
        }
        assertThat(culpables)
                .as("ADR-076: spring.threads.virtual.enabled debe ser false")
                .isEmpty();
    }

    @Test
    @DisplayName("ningun codigo de produccion crea hilos virtuales, salvo la deuda declarada")
    void codigoSinHilosVirtuales() {
        Path raiz = raiz();
        List<String> culpables = archivos(raiz, List.of("servicios", "plataforma"), ".java", "/src/main/java/").stream()
                .filter(a -> CODIGO.matcher(leer(a)).find())
                .map(a -> raiz.relativize(a).toString().replace('\\', '/'))
                .sorted()
                .toList();
        assertThat(culpables).containsExactlyElementsOf(DEUDA_CONOCIDA);
    }

    @Test
    @DisplayName("el control reconoce las formas de encenderlos (y no se dispara con un comentario)")
    void elControlDetecta() {
        assertThat(enciende("spring:\n  threads:\n    virtual:\n      enabled: true   # x\n"))
                .isTrue();
        assertThat(enciende("spring.threads.virtual.enabled=true\n")).isTrue();
        assertThat(enciende("# spring.threads.virtual.enabled=true\n    virtual:\n      enabled: false\n"))
                .isFalse();
    }

    private static boolean enciende(String texto) {
        return PROPIEDAD.matcher(texto).find() || BLOQUE.matcher(texto).find();
    }

    private static List<Path> archivos(Path raiz, List<String> carpetas, String sufijo, String dentroDe) {
        List<Path> todos = new ArrayList<>();
        for (String carpeta : carpetas) {
            try (Stream<Path> arbol = Files.walk(raiz.resolve(carpeta))) {
                arbol.filter(p -> {
                            String ruta = p.toString().replace('\\', '/');
                            return ruta.endsWith(sufijo) && ruta.contains(dentroDe) && !ruta.contains("/build/");
                        })
                        .forEach(todos::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        assertThat(todos).as("no se encontro nada que barrer").isNotEmpty();
        return todos;
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path raiz() {
        Path actual = Path.of("").toAbsolutePath();
        while (actual != null && !Files.isDirectory(actual.resolve("sql"))) {
            actual = actual.getParent();
        }
        assertThat(actual).as("raiz del repositorio").isNotNull();
        return actual;
    }
}
