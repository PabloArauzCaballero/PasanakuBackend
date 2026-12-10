package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED;
import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.dominio.ConsumoDeLimites.Estado;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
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
 * H4.S5.M2 · el adaptador real hacia {@code nucleo-financiero} contra un servidor HTTP de verdad (un socket que
 * escucha y que se apaga), en los tres niveles del contrato {@code consultarConsumoDeLimites}: correcto, limite e
 * invalido. El JSON es el que emite {@code ConsumoDeLimitesWebTest} del lado productor. Todo lo que no es una
 * respuesta valida del contrato es NO_DISPONIBLE: CU-40 deniega (falla cerrado). Solo un 404 es «no existe».
 */
class ConsumoDeLimitesPorHttpTest {

    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000041");
    private static final UUID LIMITE = UUID.fromString("eeeeeeee-0000-4000-8000-000000000042");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-cumplimiento");
    private static final String VALIDO =
            """
            {"cuentaId":"eeeeeeee-0000-4000-8000-000000000041","nivelDebidaDiligencia":"ESTANDAR",
             "alCorteDe":"2026-12-03T05:00:00Z",
             "consumos":[{"limiteId":"eeeeeeee-0000-4000-8000-000000000042",
                          "ventanaInicio":"2026-12-01T00:00:00Z","ventanaFin":"2027-01-01T00:00:00Z",
                          "montoAcumulado":{"monto":"4200.00","moneda":"BOB"},"cantidadAcumulada":8}]}
            """;

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicInteger peticiones = new AtomicInteger();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    private ConsumoDeLimitesPorHttp contra(int estado, String cuerpo, long demoraMs) throws IOException {
        return contra(estado, cuerpo, demoraMs, SERVICIO, ConfiguracionDeCircuito.porOmision());
    }

    private ConsumoDeLimitesPorHttp contra(
            int estado, String cuerpo, long demoraMs, CredencialDeServicio credencial, ConfiguracionDeCircuito circuito)
            throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/billetera/" + CUENTA + "/consumo-de-limites", intercambio -> {
            peticiones.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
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
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new ConsumoDeLimitesPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                circuito,
                credencial);
    }

    @Test
    @DisplayName("CORRECTO · la respuesta del contrato se lee con nivel, limite, importe exacto, moneda y cantidad")
    void correcto() throws Exception {
        var respuesta = contra(200, VALIDO, 0).de(CUENTA);

        assertThat(respuesta.estado()).isEqualTo(Estado.LEIDA);
        assertThat(respuesta.lectura().nivelDebidaDiligencia()).isEqualTo("ESTANDAR");
        assertThat(respuesta.lectura().consumos()).singleElement().satisfies(c -> {
            assertThat(c.limiteId()).isEqualTo(LIMITE);
            assertThat(c.montoAcumulado()).isEqualByComparingTo(new BigDecimal("4200.00"));
            assertThat(c.moneda()).isEqualTo("BOB");
            assertThat(c.cantidadAcumulada()).isEqualTo(8);
        });
        // Regla 98.6: la identidad de SERVICIO, nunca el token de una sesion.
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-cumplimiento");
    }

    @Test
    @DisplayName("LIMITE · sin consumo vigente la lista llega vacia; consumo 0.00 y cantidad 0 se aceptan")
    void limites() throws Exception {
        String vacio = VALIDO.replaceAll("(?s)\"consumos\":\\[.*\\]\\}", "\"consumos\":[]}");
        var sinConsumo = contra(200, vacio, 0).de(CUENTA);
        assertThat(sinConsumo.estado()).isEqualTo(Estado.LEIDA);
        assertThat(sinConsumo.lectura().consumos()).isEmpty();

        String cero =
                VALIDO.replace("\"4200.00\"", "\"0.00\"").replace("\"cantidadAcumulada\":8", "\"cantidadAcumulada\":0");
        var enCero = contra(200, cero, 0).de(CUENTA);
        assertThat(enCero.estado()).isEqualTo(Estado.LEIDA);
        assertThat(enCero.lectura().consumos().get(0).montoAcumulado()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("LIMITE · 404 es la unica respuesta que significa «la cuenta no existe»")
    void inexistente() throws Exception {
        assertThat(contra(404, "", 0).de(CUENTA).estado()).isEqualTo(Estado.CUENTA_INEXISTENTE);
    }

    @Test
    @DisplayName("INVALIDO · 500, 503, 401, 403, JSON roto o incompleto → NO_DISPONIBLE (deniega)")
    void respuestasMalas() throws Exception {
        assertThat(contra(500, "{}", 0).de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(contra(503, "", 0).de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(contra(401, "{}", 0).de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(contra(403, "{}", 0).de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(contra(200, "no es json", 0).de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(contra(200, "{\"cuentaId\":\"" + CUENTA + "\"}", 0)
                        .de(CUENTA)
                        .estado())
                .isEqualTo(Estado.NO_DISPONIBLE);
    }

    @Test
    @DisplayName(
            "INVALIDO · importe negativo, sin decimales, moneda ajena, cantidad negativa u otra cuenta → NO_DISPONIBLE")
    void contenidoInvalido() throws Exception {
        for (String malo : java.util.List.of(
                VALIDO.replace("\"4200.00\"", "\"-1.00\""),
                VALIDO.replace("\"4200.00\"", "\"4200\""),
                VALIDO.replace("\"4200.00\"", "4200.00"),
                VALIDO.replace("\"moneda\":\"BOB\"", "\"moneda\":\"EUR\""),
                VALIDO.replace("\"cantidadAcumulada\":8", "\"cantidadAcumulada\":-1"),
                VALIDO.replace("\"limiteId\":\"eeeeeeee-0000-4000-8000-000000000042\"", "\"limiteId\":\"x\""),
                VALIDO.replace("\"nivelDebidaDiligencia\":\"ESTANDAR\"", "\"nivelDebidaDiligencia\":\"\""),
                VALIDO.replace(
                        "\"cuentaId\":\"eeeeeeee-0000-4000-8000-000000000041\"",
                        "\"cuentaId\":\"eeeeeeee-0000-4000-8000-0000000000ff\""))) {
            assertThat(contra(200, malo, 0).de(CUENTA).estado()).as(malo).isEqualTo(Estado.NO_DISPONIBLE);
        }
    }

    @Test
    @DisplayName("INVALIDO · tarda mas que el timeout → NO_DISPONIBLE sin colgar el hilo")
    void timeout() throws Exception {
        var adaptador = contra(200, VALIDO, 1500);
        long antes = System.nanoTime();

        assertThat(adaptador.de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat((System.nanoTime() - antes) / 1_000_000).isLessThan(1200);
    }

    @Test
    @DisplayName("INVALIDO · sin credencial de servicio no sale la peticion → NO_DISPONIBLE")
    void sinCredencial() throws Exception {
        var adaptador = contra(200, VALIDO, 0, CredencialDeServicio.ninguna(), ConfiguracionDeCircuito.porOmision());

        assertThat(adaptador.de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
        assertThat(peticiones.get()).isZero();
    }

    @Test
    @DisplayName(
            "CAIDA · con el dueno apagado (nadie escucha el puerto) → NO_DISPONIBLE; tras la ventana el circuito abre y no llama")
    void caidaDelDueno() throws Exception {
        var adaptador = contra(200, VALIDO, 0, SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        assertThat(adaptador.de(CUENTA).estado()).isEqualTo(Estado.LEIDA);
        assertThat(adaptador.estadoDelCircuito()).isEqualTo(CLOSED);

        servidor.stop(0);
        servidor = null;

        for (int i = 0; i < 4; i++) {
            assertThat(adaptador.de(CUENTA).estado())
                    .as("llamada %s con el dueno apagado", i)
                    .isEqualTo(Estado.NO_DISPONIBLE);
        }
        assertThat(adaptador.estadoDelCircuito()).isEqualTo(OPEN);
        assertThat(adaptador.de(CUENTA).estado()).isEqualTo(Estado.NO_DISPONIBLE);
    }
}
