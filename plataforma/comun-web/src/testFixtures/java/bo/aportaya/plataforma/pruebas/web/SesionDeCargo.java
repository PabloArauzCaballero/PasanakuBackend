package bo.aportaya.plataforma.pruebas.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * La sesion de alguien del personal tal como la emite {@code identidad}: piso {@code BACKOFFICE} en {@code rol}, y en
 * {@code permisos} el codigo de su cargo con todo lo que la siembra le da. Sirve para probar quien entra <b>por cargo</b>: una
 * prueba que nombra los permisos a mano sigue en verde aunque la siembra se los de a quien no debe.
 */
public final class SesionDeCargo {

    private static final String SEMILLA = "infra/seeders/minimos/10-roles-y-permisos.json";

    private SesionDeCargo() {}

    public static RequestPostProcessor de(String cargo) {
        return Sesiones.de(Sesiones.USUARIO, "BACKOFFICE", permisosDe(cargo).toArray(String[]::new));
    }

    /** Lo que la siembra le da a ese cargo, con su propio codigo. */
    public static List<String> permisosDe(String cargo) {
        List<String> permisos = new ArrayList<>();
        try {
            for (JsonNode bloque :
                    new ObjectMapper().readTree(semilla().toFile()).get("bloques")) {
                if ("rol_permiso".equals(bloque.path("tabla").asText())) {
                    for (JsonNode fila : bloque.get("filas")) {
                        if (cargo.equals(fila.at("/rol_id/codigo").asText())) {
                            permisos.add(fila.at("/permiso_id/codigo").asText());
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (permisos.isEmpty()) {
            throw new IllegalArgumentException("La siembra no le da ningun permiso a «" + cargo + "»");
        }
        permisos.add(cargo);
        return permisos;
    }

    /** Los cargos a los que la siembra les da ese permiso: la lista de quien llega, sin escribirla a mano. */
    public static Set<String> cargosCon(String permiso) {
        Set<String> cargos = new TreeSet<>();
        try {
            for (JsonNode bloque :
                    new ObjectMapper().readTree(semilla().toFile()).get("bloques")) {
                if ("rol_permiso".equals(bloque.path("tabla").asText())) {
                    for (JsonNode fila : bloque.get("filas")) {
                        if (permiso.equals(fila.at("/permiso_id/codigo").asText())) {
                            cargos.add(fila.at("/rol_id/codigo").asText());
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return cargos;
    }

    private static Path semilla() {
        Path actual = Path.of("").toAbsolutePath();
        while (actual != null && !Files.exists(actual.resolve(SEMILLA))) {
            actual = actual.getParent();
        }
        if (actual == null) {
            throw new IllegalStateException("No encontre " + SEMILLA);
        }
        return actual.resolve(SEMILLA);
    }
}
