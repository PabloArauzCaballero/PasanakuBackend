package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * ADR-095 · un permiso que ningun cargo debe tener lo dice en su descripcion, con el motivo. Darselo a un cargo obliga a
 * quitar la marca, y dejar uno sin cargo obliga a ponerla: ninguna de las dos cosas pasa por descuido.
 */
class PermisosSinCargoContratoTest {

    private static final String MARCA = "Sin asignar a propósito: ";

    private static final Map<String, String> DESCRIPCIONES = new TreeMap<>();
    private static final Set<String> CONCEDIDOS = new TreeSet<>();

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void leer() throws IOException {
        var semilla = MapaDeSeguridad.delRepositorio().raiz().resolve("infra/seeders/minimos/10-roles-y-permisos.json");
        // El JSON tambien es YAML: es el lector que ya usan las pruebas de al lado.
        Map<String, Object> raiz = new Yaml().load(Files.readString(semilla));
        for (var bloque : (List<Map<String, Object>>) raiz.get("bloques")) {
            for (var fila : (List<Map<String, Object>>) bloque.getOrDefault("filas", List.of())) {
                if ("permiso".equals(bloque.get("tabla"))) {
                    DESCRIPCIONES.put((String) fila.get("codigo"), (String) fila.get("descripcion"));
                } else if ("rol_permiso".equals(bloque.get("tabla"))) {
                    CONCEDIDOS.add(((Map<String, String>) fila.get("permiso_id")).get("codigo"));
                }
            }
        }
    }

    @Test
    @DisplayName("rechaza: darle a un cargo un permiso marcado, o dejar sin cargo uno sin la marca")
    void laMarcaYLaSiembraDicenLoMismo() {
        Set<String> marcados = new TreeSet<>();
        DESCRIPCIONES.forEach((codigo, descripcion) -> {
            if (descripcion.startsWith(MARCA)) {
                marcados.add(codigo);
            }
        });
        Set<String> sinCargo = new TreeSet<>(DESCRIPCIONES.keySet());
        sinCargo.removeAll(CONCEDIDOS);

        assertThat(marcados)
                .as("para asignar un permiso marcado hay que quitarle antes la marca de la descripcion")
                .isNotEmpty()
                .isEqualTo(sinCargo);
    }

    @Test
    @DisplayName("la marca siempre trae un motivo")
    void conMotivo() {
        assertThat(DESCRIPCIONES.values().stream().filter(d -> d.startsWith(MARCA.strip())))
                .allSatisfy(d -> assertThat(d.length()).isGreaterThan(MARCA.length() + 15));
    }
}
