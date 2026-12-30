package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Lo que {@link GuardiaDelModeloA} dice que falta es lo que falta de verdad en el codigo: ni de menos (se encenderia incompleto)
 * ni de mas (impediria encenderlo ya completo). Lee los fuentes porque los oyentes viven en otros servicios.
 */
class ModeloACompletoContratoTest {

    private static final String BANDERA = "@ConditionalOnProperty(name = \"aportaya.modelo-a.habilitado\"";

    private static final Path RAIZ = raiz();
    private static final Map<Path, String> GARANTIA = fuentes(RAIZ.resolve("servicios/garantia/src/main/java"));

    @Test
    @DisplayName("los puertos sin adaptador son los que ninguna clase implementa")
    void puertos() {
        var sinAdaptador = new TreeSet<String>();
        for (Path puerto : GARANTIA.keySet()) {
            String nombre = nombre(puerto);
            if (puerto.toString().contains("/puertos/")
                    && delModeloA().values().stream().anyMatch(codigo -> menciona(codigo, nombre))
                    && GARANTIA.values().stream().noneMatch(c -> Pattern.compile("implements [^{]*\\b" + nombre + "\\b")
                            .matcher(c)
                            .find())) {
                sinAdaptador.add(nombre);
            }
        }
        assertThat(GuardiaDelModeloA.PUERTOS_SIN_ADAPTADOR).containsExactlyElementsOf(sinAdaptador);
    }

    @Test
    @DisplayName("las reglas que nadie llama son los casos de uso del modelo A que ninguna otra clase usa")
    void reglas() {
        var sueltas = new TreeSet<String>();
        delModeloA().forEach((archivo, codigo) -> {
            String nombre = nombre(archivo);
            boolean usada = GARANTIA.entrySet().stream()
                    .filter(e ->
                            !e.getKey().equals(archivo) && !nombre(e.getKey()).equals("GuardiaDelModeloA"))
                    .anyMatch(e -> menciona(e.getValue(), nombre));
            if (!usada && !nombre.equals("GuardiaDelModeloA") && !loLlamaElMarco(codigo)) {
                sueltas.add(nombre);
            }
        });
        assertThat(GuardiaDelModeloA.REGLAS_QUE_NADIE_LLAMA).containsExactlyElementsOf(sueltas);
    }

    @Test
    @DisplayName("los eventos sin oyente son los que el modelo A publica y ningun servicio escucha")
    void eventos() {
        String todos = String.join("\n", fuentes(RAIZ.resolve("servicios")).values());
        var sinOyente = new TreeSet<String>();
        for (var e : delModeloA().entrySet()) {
            if (!nombre(e.getKey()).equals("GuardiaDelModeloA")) {
                Pattern.compile("\"(garantia\\.[a-z_]+)\"")
                        .matcher(e.getValue())
                        .results()
                        .map(m -> m.group(1))
                        .filter(evento -> !todos.contains("\"aportaya." + evento + "\""))
                        .forEach(sinOyente::add);
            }
        }
        assertThat(GuardiaDelModeloA.EVENTOS_SIN_OYENTE).containsExactlyElementsOf(sinOyente);
    }

    @Test
    @DisplayName("el documento nombra cada cosa que falta")
    void documento() throws IOException {
        String documento = Files.readString(RAIZ.resolve(GuardiaDelModeloA.GUIA_PARA_ENCENDER));
        List<String> ausentes = GuardiaDelModeloA.faltantes()
                .filter(f -> !documento.contains(f))
                .toList();
        assertThat(ausentes).isEmpty();
    }

    /** Un oyente, una tarea o el adaptador de un puerto no los nombra ninguna clase: los llama Spring. */
    private static boolean loLlamaElMarco(String codigo) {
        String sin = sinComentarios(codigo);
        // La anotacion de verdad, al principio de su linea: nombrarla en un texto no cuenta.
        return Pattern.compile("(?m)^\\s*@(KafkaListener|Scheduled)\\(")
                        .matcher(sin)
                        .find()
                || sin.contains("implements SaldoDelFondoEnElMayor")
                || sin.contains("implements CriterioDeResiduo");
    }

    private static String sinComentarios(String codigo) {
        return codigo.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
    }

    @Test
    @DisplayName("una anotacion nombrada en un comentario no cuenta como llamado por Spring")
    void comentarioNoCuenta() {
        assertThat(loLlamaElMarco("// @Scheduled(cron)\n/* @KafkaListener( */\nclass X {}"))
                .isFalse();
        assertThat(loLlamaElMarco("class X {\n    @Scheduled(cron = \"x\")\n    void y() {}\n}"))
                .isTrue();
    }

    @Test
    @DisplayName("quien todavia llama al cierre viejo se nombra como motivo para no encender")
    void cierreViejo() {
        var llaman = new TreeSet<String>();
        GARANTIA.forEach((archivo, codigo) -> {
            String nombre = nombre(archivo);
            if (!nombre.equals("CierreDelCicloDelFondo")
                    && !nombre.equals("GuardiaDelModeloA")
                    && menciona(codigo, "CierreDelCicloDelFondo")) {
                llaman.add(nombre);
            }
        });
        assertThat(GuardiaDelModeloA.LLAMAN_AL_CIERRE_VIEJO).containsExactlyElementsOf(llaman);
    }

    private static Map<Path, String> delModeloA() {
        var suyas = new TreeMap<>(GARANTIA);
        suyas.values().removeIf(codigo -> !codigo.contains(BANDERA));
        assertThat(suyas).hasSizeGreaterThan(1);
        return suyas;
    }

    /** Sin comentarios: que un javadoc lo nombre no es usarlo. */
    private static boolean menciona(String codigo, String nombre) {
        return Pattern.compile("\\b" + nombre + "\\b")
                .matcher(sinComentarios(codigo))
                .find();
    }

    private static String nombre(Path archivo) {
        return archivo.getFileName().toString().replace(".java", "");
    }

    private static Map<Path, String> fuentes(Path carpeta) {
        try (var archivos = Files.walk(carpeta)) {
            var leidos = new TreeMap<Path, String>();
            for (Path a : archivos.filter(
                            p -> p.toString().endsWith(".java") && p.toString().contains("/src/main/"))
                    .toList()) {
                leidos.put(a, Files.readString(a));
            }
            return leidos;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path raiz() {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        return raiz;
    }
}
