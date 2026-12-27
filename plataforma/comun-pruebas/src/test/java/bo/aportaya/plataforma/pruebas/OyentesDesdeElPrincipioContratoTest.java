package bo.aportaya.plataforma.pruebas;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Condicion 124 · Sin {@code auto-offset-reset: earliest}, un oyente nuevo se saltea lo publicado antes de su primer arranque
 * y nadie se entera. Todo servicio con oyentes lo fija, y el que necesite lo contrario se anota aca con su motivo.
 */
class OyentesDesdeElPrincipioContratoTest {

    /** Solo lo que pierde sentido con el tiempo. No agregues uno porque su efecto no es repetible: eso se arregla. */
    private static final Map<String, String> DESDE_AHORA = Map.of(
            "ConsumidorDeEventosPublicadosKafka",
            "empuja mensajes de chat a quien esta conectado en este contenedor; releer mandaria mensajes viejos",
            "ConsumidorDeTicketsActualizadosKafka",
            "avisa de un ticket a quien esta conectado en este contenedor; lo anterior lo lee de la base al abrirlo");

    private static final Pattern LATEST = Pattern.compile("auto\\.offset\\.reset\\s*=\\s*latest");

    @Test
    @DisplayName("rechaza un servicio con oyentes que no lee desde el principio")
    void todosLeenDesdeElPrincipio() throws IOException {
        Set<String> faltan = new TreeSet<>();
        int conOyentes = 0;
        for (Path servicio : servicios()) {
            if (oyentes(servicio).isEmpty()) {
                continue;
            }
            conOyentes++;
            if (!"earliest".equals(enElYml(servicio))) {
                faltan.add(servicio.getFileName() + ": falta spring.kafka.consumer.auto-offset-reset: earliest");
            }
        }
        assertThat(conOyentes).as("si no encontro oyentes, no miro nada").isGreaterThan(5);
        assertThat(faltan).isEmpty();
    }

    @Test
    @DisplayName("rechaza un oyente que pide leer desde ahora sin estar anotado, y una anotacion que ya no corresponde")
    void lasExcepcionesEstanAnotadas() throws IOException {
        Set<String> piden = new TreeSet<>();
        for (Path servicio : servicios()) {
            for (Path oyente : oyentes(servicio)) {
                if (LATEST.matcher(Files.readString(oyente)).find()) {
                    piden.add(oyente.getFileName().toString().replace(".java", ""));
                }
            }
        }
        assertThat(piden).isEqualTo(new TreeSet<>(DESDE_AHORA.keySet()));
    }

    private static Set<Path> servicios() throws IOException {
        try (var hijos = Files.list(BaseDePrueba.raizDelRepositorio().resolve("servicios"))) {
            return hijos.filter(p -> Files.isDirectory(p.resolve("src/main/java")))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }

    private static Set<Path> oyentes(Path servicio) throws IOException {
        Set<Path> con = new TreeSet<>();
        try (var fuentes = Files.walk(servicio.resolve("src/main/java"))) {
            for (Path p : fuentes.filter(f -> f.toString().endsWith(".java")).toList()) {
                if (Files.readString(p).contains("@KafkaListener(")) {
                    con.add(p);
                }
            }
        }
        return con;
    }

    @SuppressWarnings("unchecked")
    private static Object enElYml(Path servicio) throws IOException {
        Object nodo = new Yaml()
                .loadAll(Files.readString(servicio.resolve("src/main/resources/application.yml")))
                .iterator()
                .next();
        for (String clave : new String[] {"spring", "kafka", "consumer", "auto-offset-reset"}) {
            nodo = nodo instanceof Map<?, ?> m ? m.get(clave) : null;
        }
        return nodo;
    }
}
