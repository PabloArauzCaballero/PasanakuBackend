package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.publicidad.socios.dominio.AlmacenDelSocio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Las tres subidas de archivos por HTTP DE VERDAD, con el servidor web, el filtro de idempotencia y la base con el rol
 * del servicio. MockMvc no lee el multipart de la red, y por eso no veia que el filtro consumia el cuerpo antes que el
 * controlador. Dobles declarados: el almacen de archivos y el emisor del token.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(SubidasPorHttpRealRepositorioTest.Dobles.class)
class SubidasPorHttpRealRepositorioTest extends BaseDeSocios {

    @TestConfiguration
    static class Dobles {
        @Bean
        @Primary
        AlmacenDelSocio almacenDePrueba() {
            return new DoblesDeSocios.Almacen();
        }

        @Bean
        @Primary
        DataSource comoElServicio() {
            return ComoElServicio.conRol("svc_publicidad");
        }

        /** El token es {@code usuario.rol.permiso}. */
        @Bean
        @Primary
        JwtDecoder decodificadorDePrueba() {
            return token -> {
                String[] p = token.split("\\.");
                return Jwt.withTokenValue(token)
                        .header("alg", "none")
                        .subject(p[0])
                        .claim("rol", p[1])
                        .claim("permisos", List.of(p[2]))
                        .claim("dispositivo", "prueba")
                        .issuedAt(Instant.now())
                        .expiresAt(Instant.now().plusSeconds(600))
                        .build();
            };
        }
    }

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("PUBLICIDAD_SERVICIO_CLAVE", () -> "");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
        registro.add("PUBLICIDAD_ENTREGA_PEPPER", () -> "");
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    int puerto;

    @Test
    @DisplayName(
            "reintento por HTTP real · documento del expediente: entra, repetido no se duplica y otro archivo es 409")
    void documento() throws Exception {
        verificar(
                "/socios/expedientes/" + socioNuevo() + "/documentos",
                "archivo",
                "nit.pdf",
                "application/pdf",
                pdf(),
                otro(pdf()),
                "NIT");
    }

    @Test
    @DisplayName("reintento por HTTP real · planilla de catalogo: entra, repetida no se duplica y otra planilla es 409")
    void importacion() throws Exception {
        verificar(
                "/socios/" + socioActivoConProducto() + "/importaciones",
                "planilla",
                "catalogo.csv",
                "text/csv",
                csv("Taza de prueba,,45.00,,3,HOGAR,,"),
                csv("Plato de prueba,,12.50,,3,HOGAR,,"),
                null);
    }

    @Test
    @DisplayName("reintento por HTTP real · foto de un producto: entra, repetida no se duplica y otra foto es 409")
    void imagen() throws Exception {
        UUID socio = socioActivoConProducto();
        UUID publicacion = productoSintetico(socio, "BORRADOR", "PENDIENTE");
        verificar(
                "/socios/" + socio + "/productos/" + publicacion + "/imagen",
                "archivo",
                "foto.png",
                "image/png",
                png(),
                otro(png()),
                null);
    }

    private void verificar(
            String ruta, String parte, String nombre, String mime, byte[] archivo, byte[] distinto, String tipo)
            throws Exception {
        String token = usuario() + ".BACKOFFICE.PUBLICIDAD_ANUNCIANTES";
        String clave = UUID.randomUUID().toString();
        var primera = subir(ruta, token, clave, parte, nombre, mime, archivo, tipo);
        assertThat(primera.statusCode()).as(primera.body()).isBetween(200, 299);
        var repetida = subir(ruta, token, clave, parte, nombre, mime, archivo, tipo);
        assertThat(repetida.headers().firstValue("Idempotency-Replayed")).contains("true");
        // La respuesta guardada vuelve de un JSONB: mismo contenido, otro orden de campos.
        assertThat(JSON.readTree(repetida.body())).isEqualTo(JSON.readTree(primera.body()));
        assertThat(subir(ruta, token, clave, parte, nombre, mime, distinto, tipo)
                        .statusCode())
                .isEqualTo(409);
    }

    /** El separador cambia en cada envio a proposito: la huella tiene que salir del contenido, no del sobre. */
    private HttpResponse<String> subir(
            String ruta,
            String token,
            String clave,
            String parte,
            String nombre,
            String mime,
            byte[] archivo,
            String tipo)
            throws Exception {
        String separador = "sep" + UUID.randomUUID();
        var cuerpo = new ByteArrayOutputStream();
        if (tipo != null) {
            cuerpo.writeBytes(texto(
                    "--" + separador + "\r\nContent-Disposition: form-data; name=\"tipo\"\r\n\r\n" + tipo + "\r\n"));
        }
        cuerpo.writeBytes(texto("--" + separador + "\r\nContent-Disposition: form-data; name=\"" + parte
                + "\"; filename=\"" + nombre + "\"\r\nContent-Type: " + mime + "\r\n\r\n"));
        cuerpo.writeBytes(archivo);
        cuerpo.writeBytes(texto("\r\n--" + separador + "--\r\n"));
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + ruta))
                .header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", clave)
                .header("Content-Type", "multipart/form-data; boundary=" + separador)
                .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo.toByteArray()))
                .build();
        try (var cliente = HttpClient.newHttpClient()) {
            return cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
        }
    }

    private static byte[] texto(String t) {
        return t.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] otro(byte[] original) {
        byte[] distinto = Arrays.copyOf(original, original.length + 1);
        distinto[original.length] = 7;
        return distinto;
    }
}
