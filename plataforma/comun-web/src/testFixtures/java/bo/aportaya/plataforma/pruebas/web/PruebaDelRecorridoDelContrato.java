package bo.aportaya.plataforma.pruebas.web;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Lo que un cliente manda mal es un 4xx, en TODAS las operaciones del contrato del servicio.
 *
 * <p>Levanta el servicio entero en un puerto de verdad (el corte MVC no lee los envios de archivos) y le manda, operacion
 * por operacion, los pedidos de {@link EntradasInvalidas}. Una operacion nueva entra sola: sale del contrato.
 *
 * <p>La base es propia ({@link BaseDePrueba#otraBase}): algun pedido puede resultar valido y escribir. Los servicios
 * vecinos no estan, y por eso un 503 con su codigo es una respuesta correcta. <b>Doble declarado (regla 65):</b> la
 * sesion, que trae todos los permisos del servicio para llegar hasta el fondo de cada operacion.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PruebaDelRecorridoDelContrato.SesionConTodo.class)
public abstract class PruebaDelRecorridoDelContrato {

    private static final int A_LA_VEZ = 8;

    @DynamicPropertySource
    static void baseReal(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", () -> BaseDePrueba.otraBase("recorrido"));
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @LocalServerPort
    private int puerto;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Autowired
    private JdbcTemplate jdbc;

    /** El nombre del servicio, que es el de su contrato. */
    protected abstract String servicio();

    @Test
    @DisplayName("contrato: ninguna entrada invalida, en ninguna operacion, termina en un error del servidor")
    void ningunaEntradaInvalidaRompe() throws Exception {
        SesionConTodo.permisos = rutas.getHandlerMethods().values().stream()
                .map(m -> AnnotatedElementUtils.findMergedAnnotation(m.getMethod(), Permiso.class))
                .filter(java.util.Objects::nonNull)
                .map(Permiso::value)
                .distinct()
                .toList();
        SesionConTodo.persona = jdbc.queryForObject(
                "SELECT id::text FROM identidad.usuario ORDER BY codigo_publico LIMIT 1", String.class);
        var pedidos = EntradasInvalidas.de(ContratoDelServicio.de(servicio(), SesionConTodo.persona));
        assertThat(pedidos).as("el contrato se leyo").hasSizeGreaterThan(100);

        List<String> rotas;
        try (var hilos = Executors.newFixedThreadPool(A_LA_VEZ);
                var cliente = HttpClient.newBuilder()
                        .version(HttpClient.Version.HTTP_1_1)
                        .build()) {
            List<Callable<Stream<String>>> tareas = pedidos.stream()
                    .map(p -> (Callable<Stream<String>>) () -> mandar(cliente, p))
                    .toList();
            rotas = hilos.invokeAll(tareas).stream()
                    .flatMap(java.util.concurrent.Future::resultNow)
                    .sorted()
                    .toList();
        }
        assertThat(rotas).as("operacion · que se mando mal → que contesto").isEmpty();
    }

    private Stream<String> mandar(HttpClient cliente, EntradasInvalidas.Pedido p)
            throws IOException, InterruptedException {
        var pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + p.ruta()))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer recorrido")
                .header("Accept", ContratoDelServicio.JSON)
                .method(
                        p.metodo(),
                        p.cuerpo() == null ? BodyPublishers.noBody() : BodyPublishers.ofByteArray(p.cuerpo()));
        p.cabeceras()
                .forEach((nombre, valor) -> pedido.header(
                        nombre,
                        "ninguno".equals(p.defecto())
                                        || !"Idempotency-Key".equals(nombre)
                                        || p.defecto().contains(nombre)
                                ? valor
                                : UUID.randomUUID().toString()));
        var respuesta = cliente.send(pedido.build(), BodyHandlers.ofString());
        int estado = respuesta.statusCode();
        boolean rota = estado == 500
                || estado == 502
                || estado == 504
                || (estado == 503 && !respuesta.body().contains("\"codigo\""));
        return rota ? Stream.of(p.operacion() + " · " + p.defecto() + " → " + estado) : Stream.empty();
    }

    @TestConfiguration
    static class SesionConTodo {
        static volatile List<String> permisos = List.of();
        static volatile String persona = "";

        @Bean
        @Primary
        JwtDecoder sesionConTodo() {
            return token -> Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject(persona)
                    .issuedAt(Instant.now().minusSeconds(5))
                    .expiresAt(Instant.now().plusSeconds(600))
                    .claim("rol", "BACKOFFICE")
                    .claim("permisos", permisos)
                    .claim("nivel_diligencia", "SIMPLIFICADA")
                    .claim("sesion_id", UUID.randomUUID().toString())
                    .build();
        }
    }
}
