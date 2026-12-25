package bo.aportaya.aportes.infraestructura.clientes;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H3.S1.M5 · la mitad CONSUMIDORA del pacto {@code aportes-nucleo-financiero-saldo-del-pozo}: el adaptador REAL contra un
 * servidor HTTP de verdad que responde los ejemplos del pacto, en tres niveles (correcto, limite, invalido) mas la caida del
 * dueno. Todo lo que no es una respuesta valida es VACIO: el recaudo no se informa. La mitad productora esta en
 * {@code SaldoDelPozoPactoWebTest} (nucleo-financiero).
 */
class SaldoDelPozoPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-aportes");
    private static final UUID CON_SALDO = UUID.fromString("f1320000-0000-4000-8000-000000000001");
    private static final UUID SIN_ASIENTOS = UUID.fromString("f1320000-0000-4000-8000-000000000002");
    private static final String PACTO = "aportes-nucleo-financiero-saldo-del-pozo";

    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";
    private volatile long demoraMs = 0;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> consulta = new AtomicReference<>();
    private final AtomicInteger peticiones = new AtomicInteger();

    private void arrancar() throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
            peticiones.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            consulta.set(intercambio.getRequestURI().getRawPath() + "?"
                    + intercambio.getRequestURI().getRawQuery());
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    private static String ejemplo(String interaccion) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/" + PACTO + ".json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        JsonNode pacto = JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto no tiene " + interaccion);
    }

    private SaldoDelPozoPorHttp adaptador(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new SaldoDelPozoPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                circuito,
                credencial);
    }

    @Test
    @DisplayName("CORRECTO · el ejemplo del pacto da Bs 1500.00 y va la identidad de servicio, el grupo y la moneda")
    void correcto() throws Exception {
        arrancar();
        cuerpo = ejemplo("con-saldo");
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());

        var saldo = a.saldoDelPozo(CON_SALDO, Moneda.BOB).orElseThrow();

        assertThat(saldo.monto()).isEqualByComparingTo("1500.00");
        assertThat(saldo.moneda()).isEqualTo(Moneda.BOB);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-aportes");
        assertThat(consulta.get()).isEqualTo("/contabilidad/grupos/" + CON_SALDO + "/saldo-del-pozo?moneda=BOB");
    }

    @Test
    @DisplayName("LIMITE · un grupo sin asientos tiene pozo cero (0.00): es una respuesta valida, no «no se sabe»")
    void limite() throws Exception {
        arrancar();
        cuerpo = ejemplo("sin-asientos");

        var saldo = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision())
                .saldoDelPozo(SIN_ASIENTOS, Moneda.BOB)
                .orElseThrow();

        assertThat(saldo.esCero()).isTrue();
    }

    @Test
    @DisplayName(
            "INVALIDO · 403, 404, 500, JSON roto, otro grupo, otra moneda, saldo negativo o sin dos decimales → vacio")
    void invalidos() throws Exception {
        arrancar();
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        String bueno = ejemplo("con-saldo");

        for (int malo : new int[] {403, 404, 500}) {
            estado = malo;
            cuerpo = "{}";
            assertThat(a.saldoDelPozo(CON_SALDO, Moneda.BOB))
                    .as("estado " + malo)
                    .isEmpty();
        }
        estado = 200;
        for (String roto : java.util.List.of(
                "no es json",
                "{}",
                bueno.replace("f1320000-0000-4000-8000-000000000001", "f1320000-0000-4000-8000-0000000000ff"),
                bueno.replace("\"moneda\":\"BOB\"", "\"moneda\":\"USD\""),
                bueno.replace("1500.00", "-1.00"),
                bueno.replace("1500.00", "1500"),
                bueno.replace("1500.00", "1500.005"),
                bueno.replace("\"monto\":\"1500.00\"", "\"monto\":1500.00"))) {
            cuerpo = roto;
            assertThat(a.saldoDelPozo(CON_SALDO, Moneda.BOB)).as(roto).isEmpty();
        }
    }

    @Test
    @DisplayName("INVALIDO · sin credencial no se llama a nadie; un dueno lento (mas que el timeout) → vacio")
    void sinCredencialYLento() throws Exception {
        arrancar();
        cuerpo = ejemplo("con-saldo");
        assertThat(adaptador(CredencialDeServicio.ninguna(), ConfiguracionDeCircuito.porOmision())
                        .saldoDelPozo(CON_SALDO, Moneda.BOB))
                .isEmpty();
        assertThat(peticiones.get()).isZero();

        demoraMs = 1500;
        assertThat(adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision()).saldoDelPozo(CON_SALDO, Moneda.BOB))
                .as("mayor lento")
                .isEmpty();
    }

    @Test
    @DisplayName("CAIDA · con el mayor apagado → vacio y tras la ventana el circuito abre (no se golpea al caido)")
    void caida() throws Exception {
        arrancar();
        cuerpo = ejemplo("con-saldo");
        var a = adaptador(SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        assertThat(a.saldoDelPozo(CON_SALDO, Moneda.BOB)).isPresent();

        servidor.stop(0);
        for (int i = 0; i < 4; i++) {
            assertThat(a.saldoDelPozo(CON_SALDO, Moneda.BOB))
                    .as("llamada %s con el mayor apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuito()).isEqualTo(OPEN);
    }
}
