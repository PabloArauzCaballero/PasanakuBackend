package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * La mitad CONSUMIDORA de {@code contratos/pactos/aportes-nucleo-financiero-saldo-de-quien-paga.json}: el cliente real contra un
 * servidor HTTP local que responde los ejemplos del pacto (doble declarado, regla 65).
 */
class SaldoDeQuienPagaPorHttpTest {

    private static final String PACTO = "contratos/pactos/aportes-nucleo-financiero-saldo-de-quien-paga.json";

    private record Respuesta(int estado, String cuerpo) {}

    private final Map<String, Respuesta> respuestas = new ConcurrentHashMap<>();
    private final List<String> pedidos = new CopyOnWriteArrayList<>();
    private HttpServer nucleo;
    private SaldoDeQuienPagaPorHttp saldos;

    @BeforeEach
    void levantar() throws IOException {
        nucleo = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        nucleo.createContext("/", x -> {
            pedidos.add(x.getRequestURI().toString());
            var r = respuestas.getOrDefault(x.getRequestURI().getPath(), new Respuesta(503, "{}"));
            byte[] bytes = r.cuerpo().getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(r.estado(), bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        nucleo.start();
        saldos = new SaldoDeQuienPagaPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + nucleo.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision());
    }

    @AfterEach
    void bajar() {
        nucleo.stop(0);
    }

    private void responde(String id) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(PACTO))) {
            raiz = raiz.getParent();
        }
        for (JsonNode i : new ObjectMapper()
                .readTree(Files.readString(raiz.resolve(PACTO)))
                .path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                var r = i.path("respuesta");
                String cuerpo = r.has("ejemplo")
                        ? r.path("ejemplo").toString()
                        : "{\"codigo\":\"" + r.path("codigo").asText() + "\",\"mensaje\":\"del pacto\"}";
                respuestas.put(
                        i.at("/peticion/ruta").asText(),
                        new Respuesta(r.path("estado").asInt(), cuerpo));
                return;
            }
        }
        throw new IllegalStateException("el pacto no tiene " + id);
    }

    @Test
    @DisplayName("correcto (pacto) · pregunta cual es su billetera y despues su disponible")
    void elDisponible() throws IOException {
        responde("su-billetera");
        responde("su-saldo");

        assertThat(saldos.disponible(Moneda.BOB)).contains(Dinero.de("99.99", Moneda.BOB));
        assertThat(pedidos)
                .containsExactly(
                        "/billetera/cuentas/propia?moneda=BOB",
                        "/billetera/f2100000-0000-4000-8000-0000000000a1/saldo?soloLibro=true");
    }

    @Test
    @DisplayName("limite (pacto) · sin billetera en esa moneda no se sabe, y no se pregunta el saldo de otra")
    void sinBilletera() throws IOException {
        responde("sin-billetera");

        assertThat(saldos.disponible(Moneda.USD)).isEmpty();
        assertThat(pedidos).hasSize(1);
    }

    @Test
    @DisplayName("invalido · caido, ilegible, de otra moneda o apagado: vacio, nunca cero")
    void noSeSabe() throws IOException {
        assertThat(saldos.disponible(Moneda.BOB)).as("503").isEmpty();
        responde("su-billetera");
        String ruta = "/billetera/f2100000-0000-4000-8000-0000000000a1/saldo";
        for (String malo : new String[] {
            "esto no es json",
            "{}",
            "{\"cuentaId\":\"f2100000-0000-4000-8000-0000000000a1\"}",
            "{\"cuentaId\":\"f2100000-0000-4000-8000-0000000000a1\",\"disponible\":{\"monto\":\"mucho\",\"moneda\":\"BOB\"}}",
            "{\"cuentaId\":\"f2100000-0000-4000-8000-0000000000a1\",\"disponible\":{\"monto\":\"9.00\",\"moneda\":\"USD\"}}"
        }) {
            respuestas.put(ruta, new Respuesta(200, malo));
            assertThat(saldos.disponible(Moneda.BOB)).as(malo).isEmpty();
        }
        nucleo.stop(0);
        assertThat(saldos.disponible(Moneda.BOB)).as("apagado").isEmpty();
    }
}
