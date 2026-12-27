package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Subir un archivo por el servidor REAL y con {@code Idempotency-Key}, como lo manda el backoffice. MockMvc entrega las
 * partes ya leidas y no ve lo que hace el filtro de idempotencia con el cuerpo.
 *
 * <p>Dobles declarados: la firma del token y el almacen de archivos. La base es real, con el rol {@code svc_publicidad}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class IdempotenciaPersistidaEnSubidasTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID OPERADORA = UUID.randomUUID();
    private static final HttpClient CLIENTE =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_publicidad");
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("PUBLICIDAD_SERVICIO_CLAVE", () -> "");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    @TestConfiguration
    static class TokenDeEnsayo {
        @Bean
        @Primary
        JwtDecoder decodificadorDeEnsayo() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(OPERADORA.toString())
                    .claim("rol", "OPERADOR_PUBLICIDAD")
                    .claim("permisos", List.of("PUBLICIDAD_ANUNCIANTES"))
                    .claim("sesion_id", UUID.randomUUID().toString())
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(300))
                    .build();
        }
    }

    @LocalServerPort
    private int puerto;

    @MockitoBean
    private AlmacenDelSocio almacen;

    private final DSLContext duena = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);

    @BeforeEach
    void elAlmacenGuarda() {
        when(almacen.guardar(any(), any(), any())).thenReturn("publicidad/anuncios/" + UUID.randomUUID());
    }

    @Test
    @DisplayName("la imagen de un anuncio se sube, se lista y, con la misma clave, no se duplica")
    void imagenDeAnuncio() throws Exception {
        UUID anunciante = anunciante();
        String clave = UUID.randomUUID().toString();
        var campos = Map.of("anuncianteId", anunciante.toString(), "titulo", "Dos por uno");

        var primera = subir("/anuncios/imagenes", clave, campos, "archivo", png());
        assertThat(primera.statusCode()).as(primera.body()).isEqualTo(201);
        var segunda = subir("/anuncios/imagenes", clave, campos, "archivo", png());

        // Cada envio lleva otro separador: el reintento es el mismo pedido, y responde lo mismo sin repetir nada.
        assertThat(segunda.headers().firstValue("Idempotency-Replayed")).contains("true");
        assertThat(JSON.readTree(segunda.body())).isEqualTo(JSON.readTree(primera.body()));
        assertThat(duena.fetchCount(
                        DSL.table("publicidad.pieza_creativa"), DSL.condition("anunciante_id = ?", anunciante)))
                .isEqualTo(1);
        var lista = pedir("/anuncios/imagenes?anuncianteId=" + anunciante);
        assertThat(lista.statusCode()).as(lista.body()).isEqualTo(200);
        assertThat(lista.body()).contains("Dos por uno");
    }

    @Test
    @DisplayName("rechaza la misma clave con otro archivo: no devuelve la imagen anterior como si fuera la nueva")
    void mismaClaveOtroArchivo() throws Exception {
        String clave = UUID.randomUUID().toString();
        var campos = Map.of("anuncianteId", anunciante().toString(), "titulo", "Dos por uno");
        subir("/anuncios/imagenes", clave, campos, "archivo", png());
        byte[] otro = png();
        otro[otro.length - 1] ^= 1;

        assertThat(subir("/anuncios/imagenes", clave, campos, "archivo", otro).statusCode())
                .isEqualTo(409);
    }

    @ParameterizedTest
    @CsvSource({
        "/socios/expedientes/%s/documentos, archivo",
        "/socios/%s/importaciones, planilla",
        "/socios/%s/productos/e8400000-0000-4000-8000-000000000009/imagen, archivo"
    })
    @DisplayName(
            "los archivos del socio llegan al caso de uso: contesta por el socio inexistente, no por un campo perdido")
    void archivosDelSocio(String ruta, String parte) throws Exception {
        var r = subir(
                ruta.formatted(UUID.randomUUID()), UUID.randomUUID().toString(), Map.of("tipo", "NIT"), parte, png());

        assertThat(r.body()).doesNotContain("AP-VAL-02");
        assertThat(r.statusCode()).as(r.body()).isIn(403, 404, 422);
    }

    private UUID anunciante() {
        UUID socio = new FixturaDePublicidad(duena).socio("ACTIVO");
        UUID anunciante = UUID.randomUUID();
        duena.execute(
                """
                INSERT INTO publicidad.anunciante
                    (id, tipo, socio_comercial_id, razon_social_facturacion, estado, creado_en)
                VALUES (?, 'SOCIO_COMERCIAL', ?, 'Anunciante de prueba', 'ACTIVO', now())
                """,
                anunciante,
                socio);
        return anunciante;
    }

    private HttpResponse<String> pedir(String ruta) throws Exception {
        return enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .GET());
    }

    private HttpResponse<String> subir(
            String ruta, String clave, Map<String, String> campos, String parte, byte[] archivo) throws Exception {
        String limite = "limite" + UUID.randomUUID().toString().replace("-", "");
        var cuerpo = new ByteArrayOutputStream();
        for (var campo : campos.entrySet()) {
            escribir(
                    cuerpo,
                    "--" + limite + "\r\nContent-Disposition: form-data; name=\"" + campo.getKey() + "\"\r\n\r\n"
                            + campo.getValue() + "\r\n");
        }
        escribir(
                cuerpo,
                "--" + limite + "\r\nContent-Disposition: form-data; name=\"" + parte
                        + "\"; filename=\"f.png\"\r\nContent-Type: image/png\r\n\r\n");
        cuerpo.write(archivo);
        escribir(cuerpo, "\r\n--" + limite + "--\r\n");
        return enviar(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "multipart/form-data; boundary=" + limite)
                .header("Idempotency-Key", clave)
                .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo.toByteArray())));
    }

    private static HttpResponse<String> enviar(HttpRequest.Builder pedido) throws Exception {
        return CLIENTE.send(
                pedido.header("Authorization", "Bearer token-de-ensayo")
                        .timeout(Duration.ofSeconds(30))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static void escribir(ByteArrayOutputStream cuerpo, String texto) throws IOException {
        cuerpo.write(texto.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] png() throws IOException {
        var salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1200, 600, BufferedImage.TYPE_INT_RGB), "png", salida);
        return salida.toByteArray();
    }
}
