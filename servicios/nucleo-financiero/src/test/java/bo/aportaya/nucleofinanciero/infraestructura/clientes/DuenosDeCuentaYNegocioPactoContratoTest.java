package bo.aportaya.nucleofinanciero.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentaDeCobro;
import bo.aportaya.nucleofinanciero.dominio.puertos.DirectorioDeNegocios;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * La mitad CONSUMIDORA de los dos pactos nuevos ({@code nucleo-financiero-entregas-cuenta-de-cobro.json} y {@code
 * nucleo-financiero-publicidad-negocio-que-cobra.json}): los clientes REALES contra un servidor local que contesta el
 * ejemplo del pacto. La mitad productora de {@code entregas} es {@code MiCuentaParaElRetiroPactoWebTest}.
 */
class DuenosDeCuentaYNegocioPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String CUENTA = "nucleo-financiero-entregas-cuenta-de-cobro.json";
    private static final String NEGOCIO = "nucleo-financiero-publicidad-negocio-que-cobra.json";
    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    private final AtomicInteger pedidos = new AtomicInteger();
    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String cuerpo = "{}";

    @BeforeEach
    void encender() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", pedido -> {
            pedidos.incrementAndGet();
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            pedido.getResponseHeaders().add("Content-Type", "application/json");
            pedido.sendResponseHeaders(estado, bytes.length);
            try (var salida = pedido.getResponseBody()) {
                salida.write(bytes);
            }
        });
        servidor.start();
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    private CuentaDeCobro cuentas() {
        return new CuentaDeCobroPorHttp(
                RestClient.builder(), url(), Duration.ofSeconds(1), ConfiguracionDeCircuito.porOmision());
    }

    private DirectorioDeNegocios negocios() {
        return new DirectorioDeNegociosPorHttp(
                RestClient.builder(), url(), Duration.ofSeconds(1), ConfiguracionDeCircuito.porOmision());
    }

    private void contesta(String pacto, String interaccion) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        for (JsonNode i : JSON.readTree(Files.readString(raiz.resolve("contratos/pactos/" + pacto)))
                .path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                estado = i.path("respuesta").path("estado").asInt();
                cuerpo = i.path("respuesta").has("ejemplo")
                        ? i.path("respuesta").path("ejemplo").toString()
                        : "{}";
                return;
            }
        }
        throw new IllegalStateException("sin interaccion " + interaccion);
    }

    @Test
    @DisplayName("pacto con entregas · la cuenta verificada se entiende entera; sin cuenta no es un error")
    void cuentaDeCobro() throws IOException {
        contesta(CUENTA, "verificada");
        assertThat(cuentas().deQuienPide()).isInstanceOfSatisfying(CuentaDeCobro.Cuenta.class, c -> {
            assertThat(c.verificada()).isTrue();
            assertThat(c.moneda()).isEqualTo("BOB");
            assertThat(c.enmascarado()).isEqualTo("****4321");
            assertThat(c.enEspera(OffsetDateTime.parse("2026-12-05T11:59:59Z"))).isTrue();
            assertThat(c.enEspera(OffsetDateTime.parse("2026-12-05T12:00:00Z"))).isFalse();
        });
        contesta(CUENTA, "sin-cuenta");
        assertThat(cuentas().deQuienPide()).isInstanceOf(CuentaDeCobro.SinCuenta.class);
    }

    @Test
    @DisplayName("pacto con publicidad · 200 es el negocio con su nombre; 404 es no habilitado; 500 no se pudo saber")
    void negocio() throws IOException {
        contesta(NEGOCIO, "activo");
        assertThat(negocios().consultar(SOCIO)).isEqualTo(new DirectorioDeNegocios.Habilitado("Comercio Sintetico"));
        contesta(NEGOCIO, "no-habilitado");
        assertThat(negocios().consultar(SOCIO)).isInstanceOf(DirectorioDeNegocios.NoHabilitado.class);
        estado = 500;
        assertThat(negocios().consultar(SOCIO)).isInstanceOf(DirectorioDeNegocios.NoVerificable.class);
    }

    @Test
    @DisplayName("con entregas caido el circuito se abre: se sigue contestando «no se pudo saber» sin volver a llamar")
    void circuito() {
        estado = 503;
        var cliente = cuentas();
        for (int i = 0; i < 15; i++) {
            assertThat(cliente.deQuienPide()).isInstanceOf(CuentaDeCobro.NoVerificable.class);
        }
        assertThat(pedidos).hasValue(10);
    }

    @Test
    @DisplayName("con entregas apagado de verdad (puerto cerrado) falla cerrado")
    void apagado() {
        var cliente = cuentas();
        servidor.stop(0);
        assertThat(cliente.deQuienPide()).isInstanceOf(CuentaDeCobro.NoVerificable.class);
    }
}
