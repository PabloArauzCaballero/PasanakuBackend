package bo.aportaya.plataforma.pruebas.seguridad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * CU-159 · El lado productor del pacto {@code servicios-auditoria-hechos-graves}: cada hecho lo emite el servicio de su
 * tema, con ese tipo y ese agregado, y alguna alarma lo cuenta. Si alguien renombra uno, un descuadre vuelve a no llegar
 * a nadie sin que falle ninguna otra prueba.
 */
class HechosGravesContratoTest {

    @Test
    @DisplayName("cada hecho grave del pacto se emite donde dice y suena en una alarma")
    @SuppressWarnings("unchecked")
    void seEmitenYSuenan() throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        // JSON es YAML: alcanza con el lector que ya se usa para las reglas.
        Map<String, Object> pacto = new Yaml()
                .load(Files.readString(raiz.resolve("contratos/pactos/servicios-auditoria-hechos-graves.json")));
        String reglas = Files.readString(raiz.resolve("despliegue/alertas/reglas.yml"));
        List<String> faltas = new ArrayList<>();
        for (var hecho : (List<Map<String, String>>) pacto.get("hechos")) {
            String tipo = hecho.get("tipo");
            String esquema = tipo.substring(0, tipo.indexOf('.'));
            Path fuentes = raiz.resolve("servicios/" + esquema.replace('_', '-') + "/src/main/java");
            String agregado = hecho.get("agregado").split(" ")[0];
            try (var archivos = Files.walk(fuentes)) {
                boolean loEmite = archivos.filter(p -> p.toString().endsWith(".java"))
                        .map(HechosGravesContratoTest::leer)
                        .anyMatch(t -> t.contains('"' + tipo + '"')
                                && t.contains("new EventoDominio(")
                                // El agregado de la discrepancia es el tipo de la orden, que se arma en minusculas.
                                && (t.contains('"' + agregado + '"') || t.contains("referenciaTipo().toLowerCase")));
                if (!loEmite) {
                    faltas.add(tipo + ": nadie lo emite sobre " + agregado);
                }
            }
            if (!reglas.contains("'" + tipo + "'")) {
                faltas.add(tipo + ": ninguna alarma lo cuenta");
            }
        }
        assertThat(faltas).isEmpty();
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
