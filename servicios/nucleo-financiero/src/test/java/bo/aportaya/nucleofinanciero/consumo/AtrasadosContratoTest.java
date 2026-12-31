package bo.aportaya.nucleofinanciero.consumo;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.mensajeria.ReenvioDeAtrasados;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.annotation.KafkaListener;
import org.yaml.snakeyaml.Yaml;

/**
 * Los hechos atrasados van a un tema propio por tipo. Si quien los manda y quien los lee no coinciden, se pierden sin aviso; y
 * si otro oyente los lee, a la gente le llegan avisos viejos.
 */
class AtrasadosContratoTest {

    private static final List<Class<?>> OYENTES = List.of(
            ConsumidorDeAsientosKafka.class,
            ConsumidorDeComisionDevueltaKafka.class,
            ConsumidorDeDevolucionDelFondoKafka.class);
    private static final Pattern PATRON = Pattern.compile("topicPattern\\s*=\\s*\"([^\"]+)\"");

    private static Set<String> temasDe(Class<?> oyente) {
        return Arrays.stream(oyente.getMethods())
                .map(m -> m.getAnnotation(KafkaListener.class))
                .filter(java.util.Objects::nonNull)
                .flatMap(a -> Arrays.stream(a.topics()))
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    @DisplayName(
            "cada oyente lee, de cada tema suyo, tambien el de atrasados: los dos que leen fondo_devuelto incluidos")
    void cadaTemaTieneElSuyo() {
        for (Class<?> oyente : OYENTES) {
            var temas = temasDe(oyente);
            var comunes = temas.stream()
                    .filter(t -> !t.endsWith(ReenvioDeAtrasados.SUFIJO))
                    .toList();
            assertThat(comunes).isNotEmpty();
            assertThat(temas)
                    .as(oyente.getSimpleName())
                    .hasSize(comunes.size() * 2)
                    .containsAll(comunes.stream()
                            .map(t -> t + ReenvioDeAtrasados.SUFIJO)
                            .toList());
        }
    }

    @Test
    @DisplayName("lo que aportes, entregas, garantia y tarifas pueden reenviar es exactamente lo que se lee")
    void seReenviaLoQueSeLee() throws IOException {
        Set<String> leidos = OYENTES.stream()
                .flatMap(o -> temasDe(o).stream())
                .filter(t -> t.endsWith(ReenvioDeAtrasados.SUFIJO))
                .map(t -> t.substring("aportaya.".length(), t.length() - ReenvioDeAtrasados.SUFIJO.length()))
                .collect(Collectors.toCollection(TreeSet::new));
        Set<String> permitidos = new TreeSet<>();
        for (Path servicio : servicios()) {
            var suyos = permitidosDe(servicio);
            String esquema = servicio.getFileName().toString().replace('-', '_') + ".";
            assertThat(suyos).allMatch(t -> t.startsWith(esquema));
            permitidos.addAll(suyos);
        }
        assertThat(permitidos).isEqualTo(leidos).hasSize(14);
    }

    @Test
    @DisplayName("ningun otro oyente del repositorio lee esos temas, ni por nombre ni por patron")
    void nadieMasLosLee() throws IOException {
        Set<String> nuestros = OYENTES.stream().map(Class::getSimpleName).collect(Collectors.toSet());
        Set<String> otros = new TreeSet<>();
        int mirados = 0;
        for (Path servicio : servicios()) {
            try (var fuentes = Files.walk(servicio.resolve("src/main/java"))) {
                for (Path p :
                        fuentes.filter(f -> f.toString().endsWith(".java")).toList()) {
                    String texto = Files.readString(p);
                    if (!texto.contains("@KafkaListener(")) {
                        continue;
                    }
                    mirados++;
                    String nombre = p.getFileName().toString().replace(".java", "");
                    boolean porPatron = PATRON.matcher(texto)
                            .results()
                            .map(m -> m.group(1).replace("\\\\", "\\"))
                            .anyMatch(r -> Pattern.matches(r, "aportaya.garantia.fondo_devuelto.atrasados"));
                    if (!nuestros.contains(nombre) && (porPatron || texto.contains(".atrasados\""))) {
                        otros.add(nombre);
                    }
                }
            }
        }
        assertThat(mirados).as("si no encontro oyentes, no miro nada").isGreaterThan(20);
        assertThat(otros).isEmpty();
    }

    private static List<Path> servicios() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        try (var hijos = Files.list(raiz.resolve("servicios"))) {
            return hijos.filter(p -> Files.isDirectory(p.resolve("src/main/java")))
                    .sorted()
                    .toList();
        }
    }

    private static Set<String> permitidosDe(Path servicio) throws IOException {
        // El primer documento es el que vale para todos los perfiles.
        Object nodo = new Yaml()
                .loadAll(Files.readString(servicio.resolve("src/main/resources/application.yml")))
                .iterator()
                .next();
        for (String clave : List.of("aportaya", "outbox", "atrasados", "permitidos")) {
            nodo = nodo instanceof Map<?, ?> mapa ? mapa.get(clave) : null;
        }
        return nodo == null
                ? Set.of()
                : Arrays.stream(nodo.toString().split(",")).map(String::strip).collect(Collectors.toSet());
    }
}
