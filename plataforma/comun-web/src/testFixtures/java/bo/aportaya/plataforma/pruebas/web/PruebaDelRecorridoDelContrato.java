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
import java.sql.DriverManager;
import java.sql.SQLException;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.testcontainers.containers.PostgreSQLContainer;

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
    private static final String CLAVE_DE_LOS_ROLES = "sintetica-de-prueba";
    private static final String DAR_CLAVE_A_LOS_ROLES =
            """
            DO $$ DECLARE r text; BEGIN
              FOR r IN SELECT rolname FROM pg_roles WHERE rolname LIKE 'svc\\_%' LOOP
                EXECUTE format('ALTER ROLE %I LOGIN PASSWORD %L', r, 'sintetica-de-prueba');
              END LOOP;
            END $$
            """;

    @DynamicPropertySource
    static void baseReal(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        // Sin usuario: entra con el rol de su application.yml (svc_*), asi un permiso que falta tambien se ve.
        registro.add("spring.datasource.url", () -> {
            String url = BaseDePrueba.otraBase("recorrido");
            comoDuena(url, contenedor, DAR_CLAVE_A_LOS_ROLES);
            return url;
        });
        registro.add("spring.datasource.password", () -> CLAVE_DE_LOS_ROLES);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
    }

    @Value("${spring.datasource.username}")
    private String rolDeLaBase;

    @LocalServerPort
    private int puerto;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    /** El nombre del servicio, que es el de su contrato. */
    protected abstract String servicio();

    @Test
    @DisplayName("contrato: ninguna entrada invalida, en ninguna operacion, termina en un error del servidor")
    void ningunaEntradaInvalidaRompe() throws Exception {
        assertThat(rolDeLaBase)
                .as("entra con el rol del servicio, no con la duena")
                .startsWith("svc_");
        SesionConTodo.permisos = rutas.getHandlerMethods().values().stream()
                .map(m -> AnnotatedElementUtils.findMergedAnnotation(m.getMethod(), Permiso.class))
                .filter(java.util.Objects::nonNull)
                .map(Permiso::value)
                .distinct()
                .toList();
        SesionConTodo.persona = comoDuena(
                BaseDePrueba.otraBase("recorrido"),
                BaseDePrueba.contenedor(),
                "SELECT id::text FROM identidad.usuario ORDER BY codigo_publico LIMIT 1");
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

    /** Lo que prepara la prueba, con la duena de la base; el servicio nunca entra asi. Devuelve el primer valor, si hay. */
    private static String comoDuena(String url, PostgreSQLContainer<?> contenedor, String sentencia) {
        try (var conexion = DriverManager.getConnection(url, contenedor.getUsername(), contenedor.getPassword());
                var orden = conexion.createStatement()) {
            if (!orden.execute(sentencia)) {
                return null;
            }
            try (var filas = orden.getResultSet()) {
                return filas.next() ? filas.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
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
