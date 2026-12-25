package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

class MinimosDeIndicadoresTest {

    private static final List<String> SERVICIOS =
            List.of("nucleo-financiero", "garantia", "inversiones", "entregas", "aportes", "grupos");

    @Test
    @DisplayName(
            "los mínimos que declara cada servicio son los del catálogo de indicadores, y entre todos no falta ninguno")
    void igualesAlCatalogo() throws IOException {
        Map<String, Integer> declarados = new HashMap<>();
        for (String servicio : SERVICIOS) {
            var entorno = new StandardEnvironment();
            Path yml = raiz().resolve("servicios/" + servicio + "/src/main/resources/application.yml");
            new YamlPropertySourceLoader()
                    .load(servicio, new FileSystemResource(yml))
                    .forEach(entorno.getPropertySources()::addLast);
            declarados.putAll(ConfiguracionMensajeria.minimosDe(entorno).porCodigo());
        }

        assertThat(declarados).isEqualTo(delCatalogo());
    }

    @Test
    @DisplayName("inválido: pedir un código sin mínimo declarado es un error, no un cero")
    void sinDeclarar() {
        var minimos = new MinimosDeIndicadores(Map.of("A", 5));

        assertThat(minimos.de("A")).isEqualTo(5);
        assertThatThrownBy(() -> minimos.de("B"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("B");
    }

    private static Map<String, Integer> delCatalogo() throws IOException {
        Map<String, Integer> catalogo = new HashMap<>();
        recorrer(
                new ObjectMapper()
                        .readTree(raiz().resolve("infra/seeders/minimos/23-indicadores-tableros.json")
                                .toFile()),
                catalogo);
        assertThat(catalogo).isNotEmpty();
        return catalogo;
    }

    private static void recorrer(JsonNode nodo, Map<String, Integer> catalogo) {
        if (nodo.path("minimo_casos").asInt(0) > 0) {
            catalogo.put(nodo.path("codigo").asText(), nodo.path("minimo_casos").asInt());
        }
        nodo.forEach(hijo -> recorrer(hijo, catalogo));
    }

    private static Path raiz() {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("infra/seeders/minimos"))) {
            raiz = raiz.getParent();
        }
        return raiz;
    }
}
