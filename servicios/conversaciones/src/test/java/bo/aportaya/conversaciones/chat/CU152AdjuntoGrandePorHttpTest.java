package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * R0 H-1 · CU-152 por el servidor REAL ({@code RANDOM_PORT}): el tope de 10 MB de
 * {@code spring.servlet.multipart.max-file-size} lo aplica el contenedor antes del controlador, cosa que MockMvc no
 * reproduce. 10 MB exactos llegan al caso de uso (la conversacion no existe: 404); 10 MB + 1 B tiene que salir 422
 * {@code AP-CU152-03}, no 500 {@code AP-INT-01}.
 *
 * <p>El decodificador de token es un DOBLE DECLARADO que acepta cualquier bearer como un PARTICIPANTE sintetico: lo que
 * se prueba es el multipart, no la firma (que tiene sus pruebas en comun-web). Datos SINTETICOS.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CU152AdjuntoGrandePorHttpTest {

    private static final int DIEZ_MB = 10 * 1024 * 1024;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @TestConfiguration
    static class TokenDeEnsayo {
        @Bean
        @Primary
        JwtDecoder decodificadorDeEnsayo() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(UUID.randomUUID().toString())
                    .claim("rol", "PARTICIPANTE")
                    .claim("sesion_id", UUID.randomUUID().toString())
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .build();
        }
    }

    @LocalServerPort
    private int puerto;

    @Test
    @DisplayName(
            "rechaza con 404 la conversacion inexistente: 10 MB exactos pasan el contenedor y llegan al caso de uso (R0 H-1)")
    void diezMegasExactosLleganAlCasoDeUso() throws Exception {
        var r = subir(DIEZ_MB);

        assertThat(r.statusCode()).isEqualTo(404);
        assertThat(r.body()).contains("\"AP-VAL-05\"");
    }

    @Test
    @DisplayName("rechaza 10 MB + 1 B por HTTP con 422 AP-CU152-03, no con 500 AP-INT-01 (R0 H-1)")
    void unByteDeMasEsReglaDeNegocioNoFalla() throws Exception {
        var r = subir(DIEZ_MB + 1);

        assertThat(r.statusCode()).isEqualTo(422);
        assertThat(r.body()).contains("\"AP-CU152-03\"").doesNotContain("AP-INT-01");
    }

    @Test
    @DisplayName("rechaza con 422 un byte pasado de 10 MB aunque el pedido no declare su peso; 10 MB justos entran")
    void sinDeclararElPeso() throws Exception {
        assertThat(subir(DIEZ_MB, false).statusCode()).isEqualTo(404);
        var pasado = subir(DIEZ_MB + 1, false);
        assertThat(pasado.statusCode()).isEqualTo(422);
        assertThat(pasado.body()).contains("\"AP-CU152-03\"");
    }

    private HttpResponse<String> subir(int bytes) throws Exception {
        return subir(bytes, true);
    }

    private HttpResponse<String> subir(int bytes, boolean declarado) throws Exception {
        String limite = "limite" + UUID.randomUUID().toString().replace("-", "");
        var cuerpo = new ByteArrayOutputStream(bytes + 512);
        cuerpo.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"f.jpg\"\r\n"
                        + "Content-Type: image/jpeg\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        byte[] archivo = new byte[bytes];
        // Firma JPEG: si llegara al caso de uso, el tipo por contenido lo admitiria.
        archivo[0] = (byte) 0xFF;
        archivo[1] = (byte) 0xD8;
        archivo[2] = (byte) 0xFF;
        cuerpo.write(archivo);
        cuerpo.write(("\r\n--" + limite + "--\r\n").getBytes(StandardCharsets.US_ASCII));
        var cliente =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        return cliente.send(
                HttpRequest.newBuilder(URI.create(
                                "http://localhost:" + puerto + "/conversaciones/" + UUID.randomUUID() + "/adjuntos"))
                        .timeout(Duration.ofSeconds(30))
                        .header("Authorization", "Bearer token-de-ensayo")
                        .header("Content-Type", "multipart/form-data; boundary=" + limite)
                        .POST(
                                declarado
                                        ? HttpRequest.BodyPublishers.ofByteArray(cuerpo.toByteArray())
                                        : HttpRequest.BodyPublishers.ofInputStream(
                                                () -> new java.io.ByteArrayInputStream(cuerpo.toByteArray())))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
