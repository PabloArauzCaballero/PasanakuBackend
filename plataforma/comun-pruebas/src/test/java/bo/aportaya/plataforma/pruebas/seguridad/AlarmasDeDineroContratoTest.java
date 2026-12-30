package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ALR-11 mira pares «evento → consumidor» escritos en SQL; los que nucleo escucha estan en Java. Si se separan, algo queda sin
 * vigilar. Se comparan los pares y no los eventos: uno puede tener dos consumidores y fallar uno solo.
 */
class AlarmasDeDineroContratoTest {

    /** Los unicos oyentes de nucleo que no mueven ni asientan plata: abren o frenan billeteras. Uno nuevo se vigila o se agrega aca. */
    private static final Set<String> SIN_DINERO = Set.of(
            "ConsumidorDeUsuariosKafka.java",
            "ConsumidorDeGruposKafka.java",
            "ConsumidorDeDiligenciasElevadasKafka.java",
            // Frena o libera al negocio. Si el aviso se pierde, el retiro lo pregunta igual antes de salir.
            "ConsumidorDeFrenosDeSociosKafka.java",
            // Frena o libera las salidas de una persona: no asienta plata.
            "ConsumidorDeSalidasDePersonaKafka.java",
            // Los hechos de la empresa los vigila ALR-59.
            "ConsumidorDeHechosDelErpKafka.java",
            // Anota a quien se le aviso un cobro y desde cuando: no mueve plata, y sin ese aviso el cobro no se
            // autoriza.
            "ConsumidorDeAvisosDeRestitucionKafka.java");

    private static final Path NUCLEO =
            Path.of("servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero");

    @Test
    @DisplayName(
            "ALR-11 vigila cada par evento y consumidor de dinero de nucleo: ni uno menos, ni uno que nadie consume")
    void losPedidosDeDineroSonLosQueNucleoEscucha() throws IOException {
        Path raiz = raiz();
        String sql = Files.readString(raiz.resolve("sql/40_reglas/restricciones.sql"));
        String funcion = sql.substring(sql.indexOf("FUNCTION fn_ops_pedidos_de_dinero_sin_aplicar"));
        funcion = funcion.substring(0, funcion.indexOf("$$ LANGUAGE"));
        Set<String> vigilados = new TreeSet<>();
        for (String tramo : funcion.split("UNION ALL")) {
            String consumidor = unico(tramo, "'(nucleo-financiero\\.[a-z-]+)'");
            for (String tipo : todos(tramo, "'([a-z_]+\\.[a-z_]+)'")) {
                vigilados.add(tipo + " → " + consumidor);
            }
        }

        Set<String> escuchados = new TreeSet<>();
        for (Path oyente : oyentes(raiz)) {
            if (SIN_DINERO.contains(oyente.getFileName().toString())) {
                continue;
            }
            String codigo = Files.readString(oyente);
            String consumidor =
                    unico(claseQueAplica(raiz, codigo), "String CONSUMIDOR = \"(nucleo-financiero\\.[a-z-]+)\"");
            List<String> tipos = todos(codigo, "\"aportaya\\.([a-z_]+\\.[a-z_]+)\"");
            assertThat(tipos).as("temas de " + oyente.getFileName()).isNotEmpty();
            tipos.forEach(tipo -> escuchados.add(tipo + " → " + consumidor));
        }
        assertThat(vigilados).isEqualTo(escuchados);
    }

    /** Todos los archivos de nucleo con un oyente de Kafka, no una lista escrita a mano: el que se agregue entra solo. */
    private static List<Path> oyentes(Path raiz) throws IOException {
        try (var archivos = Files.walk(raiz.resolve(NUCLEO))) {
            List<Path> hallados = archivos.filter(a -> a.toString().endsWith(".java"))
                    .filter(a -> leer(a).contains("@KafkaListener("))
                    .toList();
            assertThat(hallados).hasSizeGreaterThan(SIN_DINERO.size());
            return hallados;
        }
    }

    /** La clase del campo {@code consumo} (o {@code repartos}) del oyente: la que registra la marca. */
    private static String claseQueAplica(Path raiz, String oyente) throws IOException {
        String nombre = unico(oyente, "private final (\\w+) (?:consumo|repartos);") + ".java";
        try (var archivos = Files.walk(raiz.resolve(NUCLEO))) {
            return leer(archivos.filter(a -> a.getFileName().toString().equals(nombre))
                    .findFirst()
                    .orElseThrow());
        }
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static List<String> todos(String texto, String patron) {
        return Pattern.compile(patron)
                .matcher(texto)
                .results()
                .map((MatchResult m) -> m.group(1))
                .toList();
    }

    private static String unico(String texto, String patron) {
        List<String> hallados = todos(texto, patron);
        assertThat(hallados).as("un solo «" + patron + "»").hasSize(1);
        return hallados.getFirst();
    }

    private static Path raiz() {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        return raiz;
    }
}
