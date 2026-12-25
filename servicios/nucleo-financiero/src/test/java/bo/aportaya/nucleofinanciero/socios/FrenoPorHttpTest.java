package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.nucleofinanciero.socios.infraestructura.FrenoPorHttp;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

/**
 * El cliente de {@code publicidad.consultarFrenoDelSocio} contra un DOBLE local (regla 65: E7 todavia no esta en dev). Lo que no es
 * una respuesta completa sobre este negocio lanza —el circuito lo cuenta y contesta «no se sabe»— y nunca se lee como libre.
 */
class FrenoPorHttpTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "";
    private volatile long demoraMs;
    private volatile String pedido;

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.setExecutor(Executors.newCachedThreadPool());
        servidor.createContext("/", intercambio -> {
            pedido = intercambio.getRequestURI().getPath() + " "
                    + intercambio.getRequestHeaders().getFirst("Authorization");
            try {
                TimeUnit.MILLISECONDS.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private FrenoPorHttp cliente(CredencialDeServicio credencial) {
        return new FrenoPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                Duration.ofMillis(400),
                credencial);
    }

    private java.util.Optional<Freno> consultar() {
        return cliente(CredencialDeServicio.fija("token-sintetico")).consultar(SOCIO);
    }

    private static String freno(Object socio, Object frenado, Object version) {
        return "{\"socioId\":\"%s\",\"frenado\":%s,\"version\":%s}".formatted(socio, frenado, version);
    }

    @Test
    @DisplayName("correcto: frenado y libre, con su version y el token de servicio; version 0 es que nunca lo hubo")
    void correcto() {
        cuerpo = freno(SOCIO, true, 7);
        assertThat(consultar()).contains(new Freno(true, 7));
        assertThat(pedido).isEqualTo("/socios/interno/" + SOCIO + "/freno Bearer token-sintetico");
        cuerpo = freno(SOCIO, false, 0);
        assertThat(consultar()).contains(new Freno(false, 0));
    }

    @Test
    @DisplayName("invalido: 404, 403, 500, otro negocio, un campo que falta o una demora no son una respuesta")
    void invalido() {
        for (int malo : new int[] {404, 403, 500}) {
            estado = malo;
            assertThatThrownBy(this::consultar).as("HTTP " + malo).isInstanceOf(RuntimeException.class);
        }
        estado = 200;
        for (String raro : new String[] {
            "",
            freno(UUID.randomUUID(), false, 1),
            freno(SOCIO, "null", 1),
            freno(SOCIO, false, "null"),
            freno(SOCIO, false, -1)
        }) {
            cuerpo = raro;
            assertThatThrownBy(this::consultar).as(raro).isInstanceOf(RuntimeException.class);
        }
        cuerpo = freno(SOCIO, false, 1);
        demoraMs = 1500;
        assertThatThrownBy(this::consultar).isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName(
            "limite: publicidad todavia no puede confirmar un negocio; ese no sale, y el circuito sigue cerrado para los demas")
    void unoSinConfirmarNoFrenaALosDemas() {
        var circuito = CircuitBreaker.of(
                "freno",
                CircuitBreakerConfig.custom()
                        .slidingWindowSize(10)
                        .minimumNumberOfCalls(5)
                        .failureRateThreshold(50)
                        .build());
        estado = 503;
        cuerpo = "{\"codigo\":\"AP-CU143-08\",\"mensaje\":\"x\"}";
        for (int i = 0; i < 10; i++) {
            assertThat(circuito.executeSupplier(this::consultar)).isEmpty();
        }
        assertThat(circuito.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        estado = 200;
        cuerpo = freno(SOCIO, false, 3);
        assertThat(circuito.executeSupplier(this::consultar)).contains(new Freno(false, 3));

        // Una caida de verdad si lo abre: sin codigo, con otro, o con el codigo en otro lado.
        estado = 503;
        for (String caida : new String[] {"", "<html>", "{\"codigo\":\"AP-CU00-03\",\"mensaje\":\"AP-CU143-08\"}"}) {
            cuerpo = caida;
            assertThatThrownBy(this::consultar).as(caida).isInstanceOf(HttpServerErrorException.class);
        }
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> circuito.executeSupplier(this::consultar))
                    .isInstanceOf(HttpServerErrorException.class);
        }
        assertThat(circuito.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    @DisplayName("limite: sin credencial de servicio no se pregunta y no se sabe")
    void sinCredencial() {
        assertThat(cliente(CredencialDeServicio.fija("")).consultar(SOCIO)).isEmpty();
        assertThat(pedido).isNull();
    }
}
