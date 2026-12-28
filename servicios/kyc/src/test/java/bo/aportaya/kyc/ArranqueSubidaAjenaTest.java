package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Condicion 127 por HTTP de verdad: quien no es el titular recibe su 403 antes de que se reciba la foto. Se nota porque el
 * archivo ademas pasa del tope del servidor (8 MB), y la respuesta no es la del peso.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArranqueSubidaAjenaTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
        registro.add("ARCHIVOS_URL", () -> "http://archivos-de-prueba:9000");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    @LocalServerPort
    private int puerto;

    @Test
    @DisplayName("rechaza a quien no es el titular con 403, aunque el archivo pase del tope; un id mal formado es 400")
    void primeroElTitular() throws Exception {
        assertThat(subir(UUID.randomUUID().toString(), 9 * 1024 * 1024)).isEqualTo(403);
        assertThat(subir(UUID.randomUUID().toString(), 100)).isEqualTo(403);
        assertThat(subir("no-es-un-id", 100)).isEqualTo(400);
    }

    private int subir(String usuarioId, int bytes) throws Exception {
        String cuerpo = "--sep\r\nContent-Disposition: form-data; name=\"cara\"\r\n\r\nANVERSO\r\n--sep\r\n"
                + "Content-Disposition: form-data; name=\"archivo\"; filename=\"a.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\n" + "x".repeat(bytes) + "\r\n--sep--\r\n";
        try (var cliente = HttpClient.newHttpClient()) {
            return cliente.send(
                            HttpRequest.newBuilder(URI.create(
                                            "http://localhost:" + puerto + "/usuarios/" + usuarioId + "/documentos"))
                                    .header("Idempotency-Key", UUID.randomUUID().toString())
                                    .header("Content-Type", "multipart/form-data; boundary=sep")
                                    .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString())
                    .statusCode();
        }
    }
}
