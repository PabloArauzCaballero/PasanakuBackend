package bo.aportaya.erp.infraestructura;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H4.S5.M1 · el adaptador real hacia el libro de {@code nucleo-financiero} contra un servidor HTTP de verdad, en los
 * tres niveles del contrato: correcto, limite e invalido, mas la caida del dueno. El JSON es el que emite
 * {@code LibroContableWebTest} del lado productor. Todo lo que no es respuesta valida es VACIO: erp no cierra ni genera.
 */
class LibroContablePorHttpTest {

    private static final UUID PERIODO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000051");
    private static final UUID CUENTA = UUID.fromString("eeeeeeee-0000-4000-8000-000000000052");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-erp");
    private static final String SALDOS =
            """
            {"periodoId":"eeeeeeee-0000-4000-8000-000000000051",
             "totales":[{"debe":{"monto":"1750.50","moneda":"BOB"},"haber":{"monto":"1750.50","moneda":"BOB"}}],
             "saldos":[{"codigo":"1.1.01","tipo":"ACTIVO","saldo":{"monto":"1750.50","moneda":"BOB"}},
                       {"codigo":"2.1.01","tipo":"PASIVO","saldo":{"monto":"-20.00","moneda":"BOB"}}]}
            """;
    private static final String CUENTAS =
            """
            {"cuentas":[{"id":"eeeeeeee-0000-4000-8000-000000000052","codigo":"1.1","esCuentaDeMovimiento":false}]}
            """;

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> consulta = new AtomicReference<>();
    private final AtomicInteger peticiones = new AtomicInteger();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    private LibroContablePorHttp contra(int estado, String cuerpo, long demoraMs, CredencialDeServicio credencial)
            throws IOException {
        return contra(estado, cuerpo, demoraMs, credencial, ConfiguracionDeCircuito.porOmision());
    }

    private LibroContablePorHttp contra(
            int estado, String cuerpo, long demoraMs, CredencialDeServicio credencial, ConfiguracionDeCircuito circuito)
            throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/contabilidad/", intercambio -> {
            peticiones.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            consulta.set(intercambio.getRequestURI().getRawQuery());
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
        return new LibroContablePorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                circuito,
                credencial);
    }

    @Test
    @DisplayName("CORRECTO · totales y saldos exactos, con moneda y signo; la identidad es la de SERVICIO_ERP")
    void correcto() throws Exception {
        var saldos = contra(200, SALDOS, 0, SERVICIO).saldosDelPeriodo(PERIODO).orElseThrow();

        assertThat(saldos.totales()).singleElement().satisfies(t -> {
            assertThat(t.moneda()).isEqualTo("BOB");
            assertThat(t.debe()).isEqualByComparingTo("1750.50");
        });
        assertThat(saldos.saldos()).hasSize(2);
        assertThat(saldos.saldos().get(1).saldo()).isEqualByComparingTo("-20.00");
        assertThat(saldos.monedas()).isEqualTo(1);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-erp");

        var cuentas = contra(200, CUENTAS, 0, SERVICIO)
                .cuentasDeMovimiento(List.of(CUENTA))
                .orElseThrow();
        assertThat(cuentas).containsEntry(CUENTA, false);
        assertThat(consulta.get()).isEqualTo("ids=" + CUENTA);
    }

    @Test
    @DisplayName(
            "LIMITE · periodo sin asientos: listas vacias; dos monedas se informan como dos, nunca sumadas; sin cuentas no se llama")
    void limites() throws Exception {
        String vacio = "{\"periodoId\":\"" + PERIODO + "\",\"totales\":[],\"saldos\":[]}";
        var sinAsientos =
                contra(200, vacio, 0, SERVICIO).saldosDelPeriodo(PERIODO).orElseThrow();
        assertThat(sinAsientos.totales()).isEmpty();
        assertThat(sinAsientos.saldos()).isEmpty();

        String dos = SALDOS.replace(
                "\"totales\":[",
                "\"totales\":[{\"debe\":{\"monto\":\"1.00\",\"moneda\":\"USD\"},\"haber\":{\"monto\":\"1.00\",\"moneda\":\"USD\"}},");
        assertThat(contra(200, dos, 0, SERVICIO)
                        .saldosDelPeriodo(PERIODO)
                        .orElseThrow()
                        .monedas())
                .isEqualTo(2);

        peticiones.set(0);
        assertThat(contra(200, CUENTAS, 0, SERVICIO).cuentasDeMovimiento(List.of()))
                .contains(java.util.Map.of());
        assertThat(peticiones.get()).isZero();
    }

    @Test
    @DisplayName(
            "INVALIDO · 404, 403, 500, JSON roto, otro periodo, importe mal formado, debe y haber en monedas distintas → vacio")
    void invalidos() throws Exception {
        assertThat(contra(404, "{}", 0, SERVICIO).saldosDelPeriodo(PERIODO)).isEmpty();
        assertThat(contra(403, "{}", 0, SERVICIO).saldosDelPeriodo(PERIODO)).isEmpty();
        assertThat(contra(500, "{}", 0, SERVICIO).saldosDelPeriodo(PERIODO)).isEmpty();
        assertThat(contra(200, "no es json", 0, SERVICIO).saldosDelPeriodo(PERIODO))
                .isEmpty();
        for (String malo : List.of(
                SALDOS.replace("eeeeeeee-0000-4000-8000-000000000051", "eeeeeeee-0000-4000-8000-0000000000ff"),
                SALDOS.replace("\"1750.50\",\"moneda\":\"BOB\"},\"haber\"", "\"1750.5\",\"moneda\":\"BOB\"},\"haber\""),
                SALDOS.replace(
                        "\"haber\":{\"monto\":\"1750.50\",\"moneda\":\"BOB\"}",
                        "\"haber\":{\"monto\":\"1750.50\",\"moneda\":\"USD\"}"),
                SALDOS.replace("\"moneda\":\"BOB\"}}]}", "\"moneda\":\"EUR\"}}]}"))) {
            assertThat(contra(200, malo, 0, SERVICIO).saldosDelPeriodo(PERIODO))
                    .as(malo)
                    .isEmpty();
        }
        assertThat(contra(200, "{\"cuentas\":[{\"id\":\"x\",\"esCuentaDeMovimiento\":true}]}", 0, SERVICIO)
                        .cuentasDeMovimiento(List.of(CUENTA)))
                .isEmpty();
        assertThat(contra(200, SALDOS, 1500, SERVICIO).saldosDelPeriodo(PERIODO))
                .isEmpty();
        peticiones.set(0);
        assertThat(contra(200, SALDOS, 0, CredencialDeServicio.ninguna()).saldosDelPeriodo(PERIODO))
                .isEmpty();
        assertThat(peticiones.get()).isZero();
    }

    @Test
    @DisplayName("CAIDA · con el libro apagado (nadie escucha) → vacio; tras la ventana el circuito abre")
    void caida() throws Exception {
        var adaptador = contra(200, SALDOS, 0, SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        assertThat(adaptador.saldosDelPeriodo(PERIODO)).isPresent();

        servidor.stop(0);
        servidor = null;

        for (int i = 0; i < 4; i++) {
            assertThat(adaptador.saldosDelPeriodo(PERIODO))
                    .as("llamada %s con el libro apagado", i)
                    .isEmpty();
        }
        assertThat(adaptador.estadoDelCircuito()).isEqualTo(OPEN);
    }

    @Test
    @DisplayName("cuentas de gasto · correcto, sin ninguna, y mal formado o caido, que es «no se pudo saber»")
    void cuentasDeGasto() throws Exception {
        String una =
                "{\"cuentas\":[{\"id\":\"" + CUENTA + "\",\"codigo\":\"5.3.02\",\"nombre\":\"Gastos generales\"}]}";
        assertThat(contra(200, una, 0, SERVICIO).cuentasDeGasto("BOB").orElseThrow())
                .containsExactly(
                        new bo.aportaya.erp.dominio.LibroContable.CuentaDeGasto(CUENTA, "5.3.02", "Gastos generales"));
        assertThat(consulta.get()).isEqualTo("moneda=BOB");
        assertThat(contra(200, "{\"cuentas\":[]}", 0, SERVICIO).cuentasDeGasto("BOB"))
                .contains(List.of());
        assertThat(contra(200, una.replace("Gastos generales", " "), 0, SERVICIO)
                        .cuentasDeGasto("BOB"))
                .isEmpty();
        assertThat(contra(200, "{}", 0, SERVICIO).cuentasDeGasto("BOB")).isEmpty();
        assertThat(contra(500, "", 0, SERVICIO).cuentasDeGasto("BOB")).isEmpty();
        assertThat(contra(200, una, 1000, SERVICIO).cuentasDeGasto("BOB")).isEmpty();
    }
}
