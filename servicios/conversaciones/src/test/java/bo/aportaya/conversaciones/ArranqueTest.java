package bo.aportaya.conversaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * El esqueleto de conversaciones levanta (H3.S0.M6, ADR-070): corre la guardia por omision de {@code comun-web},
 * el decodificador de token, las sondas del {@code descriptor.yml} y mapea las rutas del contrato 0.1.0.
 *
 * <p>El JWKS apunta a una direccion que no existe a proposito, igual que en los otros servicios: el decodificador
 * la resuelve la primera vez que llega un token, no al arrancar. Sin {@code aportaya.archivos.url} el almacen de
 * archivos no se crea (ConfiguracionDeArchivos es condicional): el esqueleto arranca sin MinIO.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArranqueTest {

    private static final String SONDA_ARRIBA = "200 UP";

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

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @LocalServerPort
    private int puerto;

    @Test
    @DisplayName("arranque: el contexto levanta y todas las rutas de negocio caen bajo /conversaciones")
    void elContextoLevantaConLasRutasDelContrato() {
        var deNegocio = rutas.getHandlerMethods().keySet().stream()
                .filter(info -> info.getPathPatternsCondition() != null)
                .flatMap(info -> info.getPathPatternsCondition().getPatternValues().stream())
                .filter(ruta ->
                        !ruta.startsWith("/actuator") && !ruta.startsWith("/.well-known") && !ruta.equals("/error"))
                .toList();

        assertThat(deNegocio)
                .isNotEmpty()
                .allMatch(ruta -> ruta.startsWith("/conversaciones") || ruta.equals("/envios-fallidos/conversaciones"));
    }

    @Test
    @DisplayName("sondas: liveness y readiness responden 200 UP sin sesion, las que declara el descriptor")
    void lasSondasDelDescriptorResponden() throws Exception {
        var cliente =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        List<String> resultado = new ArrayList<>();
        for (String sonda : new String[] {"/actuator/health/liveness", "/actuator/health/readiness"}) {
            var respuesta = cliente.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + sonda))
                            .timeout(Duration.ofSeconds(5))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            resultado.add(
                    respuesta.statusCode() + (respuesta.body().contains("\"status\":\"UP\"") ? " UP" : " " + sonda));
        }
        assertThat(resultado).containsExactly(SONDA_ARRIBA, SONDA_ARRIBA);
    }
}
