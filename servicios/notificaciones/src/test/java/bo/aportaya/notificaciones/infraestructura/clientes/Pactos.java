package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/** Lee los pactos de consulta PROPUESTOS de {@code contratos/pactos/} (D-16) para servirlos desde el doble. */
final class Pactos {

    private static final ObjectMapper JSON = new ObjectMapper();

    private Pactos() {}

    /** El {@code respuesta.ejemplo} de la interacción {@code id}, como copia editable para armar bordes e inválidos. */
    static ObjectNode ejemplo(String archivo, String id) {
        try {
            Path raiz = Path.of("").toAbsolutePath();
            while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
                raiz = raiz.getParent();
            }
            JsonNode pacto = JSON.readTree(
                    Files.readString(raiz.resolve("contratos/pactos").resolve(archivo)));
            for (JsonNode i : pacto.get("interacciones")) {
                if (id.equals(i.get("id").asText())) {
                    return (ObjectNode) i.get("respuesta").get("ejemplo").deepCopy();
                }
            }
            throw new IllegalStateException("El pacto " + archivo + " no tiene la interaccion " + id);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String texto(JsonNode nodo) {
        return nodo.toString();
    }

    /** Un cliente al doble con un solo intento y tiempo corto: las pruebas de adaptador no prueban el reintento. */
    static ClienteDelDueno cliente(DuenoDeEnsayo dueno, String destino) {
        return new ClienteDelDueno(
                DuenoDeEnsayo.constructor(),
                dueno.url(),
                destino,
                CredencialDeServicio.fija("token-de-servicio-notificaciones"),
                new ResilienciaDeConsultas(
                        Duration.ofMillis(500), 1, Duration.ofMillis(10), 10, 50, Duration.ofSeconds(30)));
    }
}
