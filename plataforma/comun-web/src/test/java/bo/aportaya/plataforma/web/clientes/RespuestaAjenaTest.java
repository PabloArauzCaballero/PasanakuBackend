package bo.aportaya.plataforma.web.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.plataforma.dominio.ServicioNoDisponible;
import bo.aportaya.plataforma.web.errores.ManejadorGlobalDeErrores;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Condicion 183 · lo que contesta otro servicio no le llega a la persona ni a la bitacora. El dependido es un doble declarado
 * (un servidor HTTP local): la llamada, el cuerpo y la excepcion del cliente son reales. Los datos son inventados.
 */
class RespuestaAjenaTest {

    private static final String CORREO = "persona.inventada@ejemplo.test";
    private static final String MONTO = "1234.56";
    private static final String CON_DATO = "{\"codigo\":\"AP-CU21-05\",\"mensaje\":\"" + CORREO + " debe " + MONTO
            + "\",\"detalle\":{\"documento\":\"0000001\"}}";

    private final ListAppender<ILoggingEvent> capturado = new ListAppender<>();
    private final Logger raiz = (Logger) LoggerFactory.getLogger("bo.aportaya");
    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "";
    private volatile String tipo = "application/json";

    record Ok(boolean ok) {}

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/no-usa-el-caido", intercambio -> {
            byte[] bytes = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(200, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.createContext("/", intercambio -> {
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", tipo);
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
        capturado.start();
        raiz.addAppender(capturado);
    }

    @AfterEach
    void cerrar() {
        raiz.detachAppender(capturado);
        servidor.stop(0);
    }

    static Stream<Arguments> cuerpos() {
        return Stream.of(
                Arguments.of("con un dato", CON_DATO, "AP-CU21-05"),
                Arguments.of("vacio", "", "ninguno"),
                Arguments.of("HTML", "<html><body>" + CORREO + "</body></html>", "ninguno"),
                Arguments.of(
                        "muy largo",
                        "{\"mensaje\":\"" + (CORREO + " ").repeat(20_000) + "\",\"codigo\":\"AP-CU21-05\"}",
                        "ninguno"),
                Arguments.of("codigo que no es nuestro", "{\"codigo\":\"" + CORREO + "\"}", "ninguno"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cuerpos")
    @DisplayName("5xx: la persona recibe 503 con texto fijo; la bitacora, destino, estado y codigo")
    void cincoXx(String caso, String contesta, String codigo) {
        cuerpo = contesta;
        for (int cada : new int[] {500, 503}) {
            estado = cada;
            for (Supplier<Optional<Ok>> llamada : llamadas()) {
                capturado.list.clear();
                Throwable fallo = catchThrowable(llamada::get);

                assertThat(fallo)
                        .isExactlyInstanceOf(ServicioNoDisponible.class)
                        .hasNoCause();
                var respuesta = new ManejadorGlobalDeErrores(null).servicioNoDisponible((ServicioNoDisponible) fallo);
                assertThat(respuesta.getStatusCode().value()).isEqualTo(503);
                assertThat(respuesta.getHeaders().getFirst("Retry-After")).isEqualTo("30");
                assertThat(respuesta.getBody().codigo()).isEqualTo("AP-CU00-03");
                assertThat(respuesta.getBody().toString())
                        .doesNotContain("dependido")
                        .doesNotContain(String.valueOf(cada))
                        .doesNotContain("AP-CU21")
                        .doesNotContain(CORREO)
                        .doesNotContain(MONTO);
                soloLoPermitido(cada, codigo);
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cuerpos")
    @DisplayName("4xx: sigue vacio, y la bitacora lleva destino, estado y codigo, nunca el cuerpo")
    void cuatroXx(String caso, String contesta, String codigo) {
        cuerpo = contesta;
        for (int cada : new int[] {403, 422}) {
            estado = cada;
            for (Supplier<Optional<Ok>> llamada : llamadas()) {
                capturado.list.clear();
                assertThat(llamada.get()).isEmpty();
                soloLoPermitido(cada, codigo);
            }
        }
    }

    @Test
    @DisplayName(
            "200 ilegible (JSON roto, texto suelto, HTML): 503 con texto fijo, y nada de lo recibido en la bitacora")
    void ilegible() {
        for (String contesta : List.of(CORREO, "{\"ok\":" + CORREO, "<html>" + CORREO + "</html>")) {
            for (String cada : List.of("application/json", "text/html")) {
                cuerpo = contesta;
                tipo = cada;
                for (Supplier<Optional<Ok>> llamada : llamadas()) {
                    capturado.list.clear();
                    Throwable fallo = catchThrowable(llamada::get);
                    assertThat(fallo)
                            .isExactlyInstanceOf(ServicioNoDisponible.class)
                            .hasNoCause();
                    assertThat(fallo.getMessage()).doesNotContain(CORREO).doesNotContain("persona");
                    assertThat(capturado.list).hasSize(1);
                    assertThat(capturado.list.getFirst().getThrowableProxy()).isNull();
                    assertThat(capturado.list.getFirst().getFormattedMessage())
                            .startsWith("el servicio dependido contesto algo ilegible")
                            .doesNotContain("persona");
                }
            }
        }
    }

    @Test
    @DisplayName("una ruta del dependido rota por un tercero corta las demas un rato, y se recupera sola")
    void elCircuitoSeRecupera() throws InterruptedException {
        var cliente = new ClienteConCircuito(
                constructor(), url(), "dependido", new ConfiguracionDeCircuito(4, 50, Duration.ofMillis(300), 2));
        Supplier<Optional<Ok>> sana = () -> cliente.consultar("/no-usa-el-caido", Ok.class);
        estado = 503;
        // Por debajo del umbral, lo que no necesita al caido sigue atendido.
        assertThat(sana.get()).isPresent();
        assertThat(sana.get()).isPresent();
        assertThat(catchThrowable(() -> cliente.consultar("/x", Ok.class))).isInstanceOf(ServicioNoDisponible.class);
        assertThat(sana.get()).isPresent();

        // Riesgo declarado: el circuito es por destino. Con la mitad fallando se abre tambien para la ruta sana.
        assertThat(catchThrowable(() -> cliente.consultar("/x", Ok.class))).isInstanceOf(ServicioNoDisponible.class);
        assertThat(cliente.estado()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(sana.get()).as("abierto: vacio, falla cerrado").isEmpty();

        // Pasada la espera, dos llamadas buenas lo cierran sin que nadie toque nada.
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> sana.get().isPresent());
        assertThat(sana.get()).isPresent();
        assertThat(cliente.estado()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    @DisplayName("404 es «no lo tiene»: vacio y sin ruido en la bitacora")
    void noLoTiene() {
        estado = 404;
        cuerpo = CON_DATO;
        for (Supplier<Optional<Ok>> llamada : llamadas()) {
            assertThat(llamada.get()).isEmpty();
        }
        assertThat(capturado.list).isEmpty();
    }

    @Test
    @DisplayName("red caida: vacio, y la bitacora no lleva la direccion ni la pila")
    void redCaida() {
        servidor.stop(0);
        var cliente = new ClienteDeServicio(constructor(), url(), "dependido");
        assertThat(cliente.consultar("/personas/" + CORREO, Ok.class)).isEmpty();
        assertThat(capturado.list).hasSize(1);
        var evento = capturado.list.getFirst();
        assertThat(evento.getThrowableProxy()).isNull();
        assertThat(evento.getFormattedMessage())
                .contains("dependido")
                .contains("ConnectException")
                .doesNotContain(CORREO)
                .doesNotContain("127.0.0.1");
    }

    private void soloLoPermitido(int cada, String codigo) {
        assertThat(capturado.list).hasSize(1);
        var evento = capturado.list.getFirst();
        assertThat(evento.getThrowableProxy())
                .as("una pila adjunta copia el cuerpo")
                .isNull();
        assertThat(evento.getFormattedMessage())
                .startsWith("el servicio dependido respondio " + cada + " codigo=" + codigo + " trazaId=")
                .hasSizeLessThan(200)
                .doesNotContain(CORREO)
                .doesNotContain(MONTO);
    }

    private List<Supplier<Optional<Ok>>> llamadas() {
        var simple = new ClienteDeServicio(constructor(), url(), "dependido");
        var conCircuito = new ClienteConCircuito(
                constructor(), url(), "dependido", new ConfiguracionDeCircuito(50, 50, Duration.ofSeconds(30), 2));
        return List.of(
                () -> simple.consultar("/x", Ok.class),
                () -> simple.pedir("/x", "{}", Ok.class),
                () -> conCircuito.consultar("/x", Ok.class),
                () -> conCircuito.pedir("/x", "{}", "clave", Ok.class));
    }

    private String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private static RestClient.Builder constructor() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(2_000);
        return RestClient.builder().requestFactory(fabrica);
    }

    @Test
    @DisplayName(
            "200 que no se puede leer: la bitacora dice la clase del fallo y el campo, nunca el valor (condicion 238)")
    void ilegibleConSuCausa() {
        estado = 200;
        cuerpo = "{\"ok\":true,\"zonaHoraria\":\"" + CORREO + "\"}";
        var estricto = new com.fasterxml.jackson.databind.ObjectMapper()
                .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var constructor = RestClient.builder().messageConverters(convertidores -> {
            convertidores.clear();
            convertidores.add(
                    new org.springframework.http.converter.json.MappingJackson2HttpMessageConverter(estricto));
        });
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();

        assertThat(catchThrowable(() -> new ClienteDeServicio(constructor, url, "dependido").consultar("/x", Ok.class)))
                .isExactlyInstanceOf(ServicioNoDisponible.class)
                .hasNoCause();

        assertThat(capturado.list).singleElement().satisfies(linea -> assertThat(linea.getFormattedMessage())
                .contains("dependido", "causa=UnrecognizedPropertyException", "campo=zonaHoraria")
                .doesNotContain(CORREO));
    }
}
