package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import bo.aportaya.nucleofinanciero.infraestructura.CotizadorPorHttp;
import bo.aportaya.plataforma.dominio.Reloj;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * La mitad CONSUMIDORA del pacto {@code contratos/pactos/nucleo-financiero-tarifas-cotizar-comision.json}: el pago a un
 * aliado REAL (CU-13, PostgreSQL y {@link CotizadorPorHttp}) contra un DOBLE de tarifas (regla 65) que rechaza lo mismo
 * que ella: una clave que no es UUID (400) y una peticion sin la identidad de servicio (403). Que la tarifas de verdad
 * se comporta asi lo prueban {@code CotizarComisionDeNucleoPactoWebTest} y {@code CU30CompraAAliadoRolRealTest}.
 */
class CU13PactoTarifasTest extends BaseDePagoAlAliado {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/nucleo-financiero-tarifas-cotizar-comision.json";
    private static final String IDENTIDAD = "servicio-publicidad";

    private record Pedido(String clave, JsonNode cuerpo, int estado) {}

    private final List<Pedido> pedidos = new CopyOnWriteArrayList<>();
    private HttpServer tarifas;
    private String contesta;

    @BeforeEach
    void levantar() throws IOException {
        contesta = "pago-al-aliado";
        tarifas = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        tarifas.createContext("/", this::atender);
        tarifas.start();
        conToken();
        pagoCU = pagoCon(
                Reloj.delSistema(),
                conRespaldo(new CotizadorPorHttp(
                        clienteEstricto(),
                        "http://127.0.0.1:" + tarifas.getAddress().getPort(),
                        "GENERAL",
                        Duration.ofSeconds(2))));
    }

    @AfterEach
    void bajar() {
        SecurityContextHolder.clearContext();
        tarifas.stop(0);
    }

    private static void conToken() {
        var jwt = Jwt.withTokenValue(IDENTIDAD)
                .header("alg", "none")
                .subject("publicidad")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(jwt, null));
    }

    private static JsonNode interaccion(String id) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        for (JsonNode i : JSON.readTree(Files.readString(p.resolve(PACTO))).path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene " + id);
    }

    private void atender(HttpExchange pedido) throws IOException {
        var cuerpo = JSON.readTree(pedido.getRequestBody().readAllBytes());
        String clave = pedido.getRequestHeaders().getFirst("Idempotency-Key");
        String id = contesta;
        if (!("Bearer " + IDENTIDAD).equals(pedido.getRequestHeaders().getFirst("Authorization"))) {
            id = "servicio-con-otro-hecho";
        } else if (!esUuid(clave)) {
            id = "clave-que-no-es-uuid";
        }
        JsonNode r = interaccion(id).path("respuesta");
        JsonNode salida = r.has("ejemplo") ? r.path("ejemplo") : error(r);
        pedidos.add(new Pedido(clave, cuerpo, r.path("estado").asInt()));
        byte[] bytes = salida.toString().getBytes(StandardCharsets.UTF_8);
        pedido.getResponseHeaders().add("Content-Type", "application/json");
        pedido.sendResponseHeaders(r.path("estado").asInt(), bytes.length);
        try (var cuerpoDeSalida = pedido.getResponseBody()) {
            cuerpoDeSalida.write(bytes);
        }
    }

    private static ObjectNode error(JsonNode r) {
        var e = JSON.createObjectNode();
        e.put("codigo", r.path("codigo").asText()).put("mensaje", "del pacto");
        e.putObject("detalle").put("gratuita", "true");
        return e;
    }

    private static boolean esUuid(String clave) {
        try {
            return UUID.fromString(clave).toString().equals(clave);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Test
    @DisplayName(
            "cuadre · pacto correcto: nucleo manda exactamente la peticion del pacto y el aliado cobra precio menos comision")
    void correcto() throws Exception {
        var pago = pagar("pago-" + compra, retencion, publicidad);

        var esperado = (ObjectNode)
                interaccion("pago-al-aliado").at("/peticion/cuerpo").deepCopy();
        esperado.put("referenciaId", retencion.toString());
        assertThat(pedidos).hasSize(1);
        assertThat(pedidos.get(0).cuerpo()).isEqualTo(esperado);
        assertThat(pago.montoAlAliado().monto()).isEqualByComparingTo("114.00");
        assertThat(pago.comision().monto()).isEqualByComparingTo("6.00");
        var sumas = sistemaFx.sumas(pago.transaccionId());
        System.out.println("CUADRE | debe=" + sumas[0] + " haber=" + sumas[1]);
        assertThat(sumas[0]).isEqualByComparingTo(sumas[1]).isEqualByComparingTo("120.00");
    }

    @Test
    @DisplayName(
            "rechaza · pacto: si a la compra le falta su tarifa no se paga, no hay asiento y al cargarla se paga una vez")
    void sinConcepto() {
        contesta = "sin-concepto";
        var falla = catchThrowable(() -> pagar("pago-" + compra, retencion, publicidad));
        assertThat(codigo(falla)).isEqualTo("AP-CU13-11");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
        assertThat(asientosDe(retencion)).isZero();

        contesta = "gratuita";
        pagar("pago-" + compra, retencion, publicidad);
        assertThat(asientosDe(retencion)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre · pacto limite: una compra gratuita en el tarifario cotiza 0 y el aliado recibe el precio entero")
    void gratuita() {
        contesta = "gratuita";

        assertThat(pagar("pago-" + compra, retencion, publicidad)
                        .montoAlAliado()
                        .monto())
                .isEqualByComparingTo("120.00");
    }

    @Test
    @DisplayName("reintento · tras un rechazo manda la MISMA clave, y la compra se paga una sola vez")
    void reintentoConLaMismaClave() {
        SecurityContextHolder.clearContext(); // sin la identidad de servicio tarifas responde 403
        var falla = catchThrowable(() -> pagar("pago-" + compra, retencion, publicidad));
        assertThat(codigo(falla)).isEqualTo("AP-CU13-11");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");
        assertThat(asientosDe(retencion)).isZero();

        conToken();
        var pago = pagar("pago-" + compra, retencion, publicidad);
        var repetido = pagar("otra-" + compra, retencion, publicidad);

        assertThat(repetido.transaccionId()).isEqualTo(pago.transaccionId());
        assertThat(asientosDe(retencion)).isEqualTo(1);
        assertThat(pedidos).extracting(Pedido::estado).containsExactly(403, 201);
        assertThat(pedidos)
                .extracting(Pedido::clave)
                .containsOnly(pedidos.get(0).clave());
        System.out.println("IDEMPOTENCIA | tres pedidos, un asiento, clave "
                + pedidos.get(0).clave());
    }
}
