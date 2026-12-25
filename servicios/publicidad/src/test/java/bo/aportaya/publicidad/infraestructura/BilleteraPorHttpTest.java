package bo.aportaya.publicidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Apartado;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * CORR-C H5 · el adaptador real hacia {@code nucleo-financiero} 1.9.0 contra un servidor HTTP de verdad, en los tres
 * niveles del contrato (correcto, limite, invalido) y con el dueno apagado. Los cuerpos son los del contrato de nucleo
 * ({@code SalidaRetencion}, {@code SalidaPagoAlAliado}, {@code Error}); el lado productor lo prueba
 * {@code CU13PagoAlAliadoTest}. Todo lo que no es una respuesta valida es NO_DISPONIBLE (falla cerrado).
 */
class BilleteraPorHttpTest {

    private static final UUID RETENCION = UUID.fromString("b9000000-0000-4000-8000-0000000000a1");
    private static final UUID TRANSACCION = UUID.fromString("b9000000-0000-4000-8000-0000000000a2");
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");
    private static final OffsetDateTime VENCE = OffsetDateTime.of(2026, 12, 11, 12, 0, 0, 0, ZoneOffset.UTC);

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> clave = new AtomicReference<>();
    private final AtomicReference<String> ruta = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    private BilleteraPorHttp contra(int estado, String cuerpo, CredencialDeServicio credencial) throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/billetera/", intercambio -> {
            ruta.set(intercambio.getRequestURI().getPath());
            cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            clave.set(intercambio.getRequestHeaders().getFirst("Idempotency-Key"));
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
        return adaptador("http://127.0.0.1:" + servidor.getAddress().getPort(), credencial);
    }

    private static BilleteraPorHttp adaptador(String url, CredencialDeServicio credencial) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new BilleteraPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 1),
                credencial);
    }

    private static String error(String codigo) {
        return "{\"codigo\":\"" + codigo + "\",\"mensaje\":\"x\",\"trazaId\":\"t\"}";
    }

    static Apartado apartado(BigDecimal monto) {
        return new Apartado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                monto,
                "BOB",
                VENCE,
                UUID.fromString("00000000-0000-4000-8000-00000000000a"),
                "clave-de-la-persona",
                java.util.Optional.of("evidencia-sintetica"));
    }

    @Test
    @DisplayName("correcto: retener 201 → HECHO con la retención y su vencimiento; la clave viaja tal cual")
    void retener() throws IOException {
        var b = contra(
                201,
                "{\"retencionId\":\"" + RETENCION + "\",\"saldoDisponible\":{\"monto\":\"0.00\",\"moneda\":\"BOB\"},"
                        + "\"saldoRetenido\":{\"monto\":\"120.00\",\"moneda\":\"BOB\"},\"expiraEn\":\"" + VENCE + "\"}",
                SERVICIO);
        var r = b.retener(apartado(new BigDecimal("120.00")), "k-1");
        assertThat(r.resultado()).isEqualTo(Resultado.HECHO);
        assertThat(r.referenciaId()).contains(RETENCION);
        assertThat(r.expiraEn()).contains(VENCE);
        assertThat(clave.get()).isEqualTo("k-1");
        assertThat(ruta.get()).isEqualTo("/billetera/retenciones");
        assertThat(cuerpoRecibido.get())
                .contains("\"confirmacionDeCompra\":{")
                .contains("\"publicacionId\":\"00000000-0000-4000-8000-00000000000a\"")
                .contains("\"claveDeCompra\":\"clave-de-la-persona\"")
                .contains("\"evidenciaMfa\":\"evidencia-sintetica\"");
    }

    @Test
    @DisplayName("límite: sin confirmación no viaja el campo entero (vacío sería un 400 de esquema); decide núcleo")
    void retenerSinConfirmacion() throws IOException {
        for (String falta : new String[] {null, " "}) {
            var a = apartado(BigDecimal.TEN);
            contra(422, error("AP-CU13-12"), SERVICIO)
                    .retener(
                            new Apartado(
                                    a.compraId(),
                                    a.cuentaBilleteraId(),
                                    a.monto(),
                                    a.moneda(),
                                    a.expiraEn(),
                                    a.publicacionId(),
                                    a.claveDeCompra(),
                                    java.util.Optional.ofNullable(falta)),
                            "k");
            assertThat(cuerpoRecibido.get())
                    .contains("COMPRA_A_ALIADO")
                    .doesNotContain("confirmacionDeCompra")
                    .doesNotContain("evidenciaMfa");
        }
    }

    @Test
    @DisplayName(
            "límite: lo que se arregla del otro lado (tarifas sin contestar o mal cargada, servicio sin permiso, 429) se reintenta")
    void pasajeros() throws IOException {
        for (var caso : java.util.Map.of(
                        "AP-CU13-06",
                        422,
                        "AP-CU13-07",
                        422,
                        "AP-CU13-11",
                        422,
                        "AP-CU13-09",
                        403,
                        "AP-SEG-01",
                        403,
                        "OTRO",
                        429)
                .entrySet()) {
            assertThat(contra(caso.getValue(), error(caso.getKey()), SERVICIO)
                            .pagar(RETENCION, "k")
                            .resultado())
                    .as(caso.getKey())
                    .isEqualTo(Resultado.NO_DISPONIBLE);
        }
        assertThat(contra(422, error("AP-CU13-10"), SERVICIO)
                        .pagar(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.RECHAZADA);
    }

    @Test
    @DisplayName("inválido: AP-CU13-12 y AP-CU13-13 de núcleo se distinguen de cualquier otro rechazo")
    void sinConfirmar() throws IOException {
        assertThat(contra(422, error("AP-CU13-12"), SERVICIO)
                        .retener(apartado(BigDecimal.TEN), "k")
                        .resultado())
                .isEqualTo(Resultado.SIN_CONFIRMACION);
        assertThat(contra(422, error("AP-CU13-13"), SERVICIO)
                        .retener(apartado(BigDecimal.TEN), "k")
                        .resultado())
                .isEqualTo(Resultado.CONFIRMACION_INVALIDA);
    }

    @Test
    @DisplayName("correcto: pagar 200 → HECHO con la transacción, con la identidad de SERVICIO (no la de la sesión)")
    void pagar() throws IOException {
        var b = contra(
                200,
                "{\"transaccionId\":\"" + TRANSACCION + "\",\"retencionId\":\"" + RETENCION + "\",\"montoAlAliado\":"
                        + "{\"monto\":\"120.00\",\"moneda\":\"BOB\"},\"comision\":{\"monto\":\"0.00\",\"moneda\":\"BOB\"}}",
                SERVICIO);
        var r = b.pagar(RETENCION, "k-2");
        assertThat(r.resultado()).isEqualTo(Resultado.HECHO);
        assertThat(r.referenciaId()).contains(TRANSACCION);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
        assertThat(ruta.get()).isEqualTo("/billetera/retenciones/" + RETENCION + "/pago-a-aliado");
    }

    @Test
    @DisplayName("correcto: marcar 204 y liberar 200 → HECHO")
    void marcarYLiberar() throws IOException {
        assertThat(contra(204, "", SERVICIO)
                        .marcarEjecucionPendiente(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.HECHO);
        assertThat(ruta.get()).endsWith("/ejecucion-pendiente");
        var liberar = contra(200, "{\"retencionId\":\"" + RETENCION + "\"}", SERVICIO);
        assertThat(liberar.liberar(RETENCION, "k").resultado()).isEqualTo(Resultado.HECHO);
        // Revisión F1-bis: la cancelación usa la ruta de servicio, nunca /cierre con el token de la persona.
        assertThat(ruta.get()).isEqualTo("/billetera/retenciones/" + RETENCION + "/liberacion-de-compra");
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
    }

    @Test
    @DisplayName(
            "límite: 422 AP-CU13-03 (ya cerrada: el vencimiento ganó) → YA_CERRADA; AP-CU13-01 → SALDO_INSUFICIENTE")
    void codigosDelContrato() throws IOException {
        assertThat(contra(422, error("AP-CU13-03"), SERVICIO)
                        .pagar(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.YA_CERRADA);
        assertThat(contra(422, error("AP-CU13-01"), SERVICIO)
                        .retener(apartado(BigDecimal.TEN), "k")
                        .resultado())
                .isEqualTo(Resultado.SALDO_INSUFICIENTE);
        // Cancelar una compra cuya entrega ya se confirmo (o que ya se cerro): AP-CU13-03 → YA_CERRADA; una retencion
        // que no es de compra (AP-CU13-05) es un rechazo definitivo.
        assertThat(contra(422, error("AP-CU13-03"), SERVICIO)
                        .liberar(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.YA_CERRADA);
        assertThat(contra(422, error("AP-CU13-05"), SERVICIO)
                        .liberar(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.RECHAZADA);
    }

    @Test
    @DisplayName("inválido: otro 4xx → RECHAZADA (definitivo); 4xx ilegible → RECHAZADA")
    void rechazos() throws IOException {
        assertThat(contra(422, error("AP-CU13-05"), SERVICIO)
                        .pagar(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.RECHAZADA);
        assertThat(contra(403, "no es json", SERVICIO).pagar(RETENCION, "k").resultado())
                .isEqualTo(Resultado.RECHAZADA);
    }

    @Test
    @DisplayName("inválido: 5xx, 2xx ilegible o sin credencial de servicio → NO_DISPONIBLE, nunca HECHO")
    void noDisponible() throws IOException {
        assertThat(contra(503, "", SERVICIO).pagar(RETENCION, "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(contra(200, "{\"otra\":\"cosa\"}", SERVICIO)
                        .pagar(RETENCION, "k")
                        .resultado())
                .isEqualTo(Resultado.NO_DISPONIBLE);
        var sinCredencial = contra(200, "{}", CredencialDeServicio.ninguna());
        assertThat(sinCredencial.pagar(RETENCION, "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(sinCredencial.marcarEjecucionPendiente(RETENCION, "k").resultado())
                .isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(sinCredencial.liberar(RETENCION, "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
    }

    @Test
    @DisplayName("caída: nucleo apagado (nadie escucha el puerto) → NO_DISPONIBLE en las cuatro operaciones")
    void nucleoApagado() throws IOException {
        var b = contra(200, "{}", SERVICIO);
        int puerto = servidor.getAddress().getPort();
        apagar();
        var apagado = adaptador("http://127.0.0.1:" + puerto, SERVICIO);
        assertThat(apagado.retener(apartado(BigDecimal.TEN), "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(apagado.marcarEjecucionPendiente(RETENCION, "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(apagado.pagar(RETENCION, "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(apagado.liberar(RETENCION, "k").resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
        assertThat(b).isNotNull();
    }
}
