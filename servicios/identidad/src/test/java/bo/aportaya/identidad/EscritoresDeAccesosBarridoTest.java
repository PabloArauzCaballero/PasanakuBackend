package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ADR-095 · cada lugar que le da un rol a alguien, en todos los servicios, y por que no esquiva a la segunda persona. Uno
 * nuevo hace fallar esta prueba hasta que se escriba su razon.
 */
class EscritoresDeAccesosBarridoTest {

    private static final Pattern ESCRITURA = Pattern.compile(
            "accesos\\.asignar\\(|insertInto\\(ASIGNACION_ROL|INSERT\\s+INTO\\s+(?:identidad\\.)?asignacion_rol\\b");

    private static final Map<String, String> CONOCIDOS = new TreeMap<>(Map.of(
            "AccesosRepositorio", "la escritura misma: la llaman los de abajo",
            "CU08AsignarRol",
                    "lo llaman GobiernoDeAccesos, que antes pregunta si hace falta otra persona, y la aprobacion",
            "UsuariosInternosRepositorio",
                    "el alta: GestionarUsuariosInternos decide antes si da el rol o lo deja pedido",
            "ActivacionPorVerificacionKyc", "solo PARTICIPANTE, al aprobarse la identidad de un cliente",
            "InvitacionesDeSocio", "solo ANUNCIANTE, a los usuarios de un socio"));

    @Test
    @DisplayName("rechaza: un lugar nuevo que da roles sin decir por que respeta a la segunda persona")
    void todosLosEscritoresEstanDeclarados() {
        assertThat(escritores()).containsExactlyInAnyOrderElementsOf(CONOCIDOS.keySet());
    }

    private static java.util.Set<String> escritores() {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("servicios"))) {
            raiz = raiz.getParent();
        }
        try (Stream<Path> fuentes = Files.walk(raiz.resolve("servicios"))) {
            return fuentes.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> p.toString().contains("/src/main/java/"))
                    .filter(p -> ESCRITURA.matcher(leer(p)).find())
                    .map(p -> p.getFileName().toString().replace(".java", ""))
                    .collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String leer(Path archivo) {
        try {
            return Files.readString(archivo);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
