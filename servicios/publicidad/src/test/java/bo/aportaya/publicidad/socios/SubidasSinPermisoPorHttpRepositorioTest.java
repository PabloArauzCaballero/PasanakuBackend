package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.HttpReal;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Condicion 127 por HTTP de verdad: el permiso se decide antes de recibir el archivo. Se nota en la respuesta: un pedido
 * que ademas pasa del tope del servidor contesta el permiso (403), no el peso (413). Un token de este ensayo es
 * sintetico.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(HttpReal.class)
class SubidasSinPermisoPorHttpRepositorioTest extends BaseDeSocios {

    private static final int PASADO =
            51 * 1024 * 1024; // mas que un archivo (50 MB), menos que el pedido entero (60 MB)

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        HttpReal.configurar(registro);
    }

    @LocalServerPort
    int puerto;

    @Test
    @DisplayName(
            "rechaza sin permiso con 403 aunque el archivo pase del tope, declare o no su peso, y con clave o sin ella")
    void sinPermiso() throws Exception {
        for (boolean declarado : new boolean[] {true, false}) {
            for (boolean conClave : new boolean[] {true, false}) {
                assertThat(subir("PARTICIPANTE", PASADO, declarado, conClave))
                        .as("declarado %s, clave %s", declarado, conClave)
                        .isEqualTo(403);
            }
        }
    }

    @Test
    @DisplayName("rechaza con 413 el archivo de quien si tiene permiso cuando pasa del tope, declare o no su peso")
    void conPermisoPasadoDePeso() throws Exception {
        assertThat(subir("PUBLICIDAD_ANUNCIANTES", PASADO, true, true)).isEqualTo(413);
        assertThat(subir("PUBLICIDAD_ANUNCIANTES", PASADO, false, true)).isEqualTo(413);
    }

    private int subir(String permiso, int bytes, boolean declarado, boolean conClave) throws Exception {
        byte[] cuerpo = new byte[bytes];
        byte[] cabeza = ("--sep\r\nContent-Disposition: form-data; name=\"tipo\"\r\n\r\nNIT\r\n--sep\r\n"
                        + "Content-Disposition: form-data; name=\"archivo\"; filename=\"nit.pdf\"\r\n"
                        + "Content-Type: application/pdf\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII);
        byte[] cola = "\r\n--sep--\r\n".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(cabeza, 0, cuerpo, 0, cabeza.length);
        System.arraycopy(cola, 0, cuerpo, bytes - cola.length, cola.length);
        InputStream flujo = new ByteArrayInputStream(cuerpo);
        var pedido = HttpRequest.newBuilder(URI.create(
                        "http://127.0.0.1:" + puerto + "/socios/expedientes/" + UUID.randomUUID() + "/documentos"))
                .header("Authorization", "Bearer " + HttpReal.token(usuario(), "BACKOFFICE", permiso))
                .header("Content-Type", "multipart/form-data; boundary=sep")
                .POST(declarado ? BodyPublishers.ofByteArray(cuerpo) : BodyPublishers.ofInputStream(() -> flujo));
        if (conClave) {
            pedido.header("Idempotency-Key", UUID.randomUUID().toString());
        }
        try (var cliente = HttpClient.newHttpClient()) {
            return cliente.send(pedido.build(), HttpResponse.BodyHandlers.ofString())
                    .statusCode();
        }
    }
}
