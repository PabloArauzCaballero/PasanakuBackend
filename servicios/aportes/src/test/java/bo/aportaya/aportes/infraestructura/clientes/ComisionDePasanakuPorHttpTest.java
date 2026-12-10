package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import bo.aportaya.aportes.aplicacion.ComisionDePasanaku.Pedido;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * H3.S8.M3 · el adaptador REAL {@link ComisionDePasanakuPorHttp} contra un servidor HTTP local (JDK) que habla el cuerpo del
 * pacto {@code contratos/pactos/aportes-tarifas-cotizar-comision.json} (la mitad productora es
 * {@code CotizarComisionPactoWebTest} de tarifas). Tres niveles (regla 65): correcto, limite e invalido. Lo que importa: lo
 * que SALE es exactamente lo que el pacto dice (la cuota como base, sin descuento ni segmento, con la clave de
 * idempotencia) y todo lo que no sea una cotizacion completa y coherente es {@code Optional.empty()} (la orden no se
 * emite, AP-CU21-12). El servidor es un doble declarado; no es `tarifas`.
 */
class ComisionDePasanakuPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final UUID PERIODO = UUID.fromString("c8300000-0000-4000-8000-0000000000a1");
    private static final UUID GRUPO = UUID.fromString("c8300000-0000-4000-8000-0000000000a2");

    /** Un `tarifas` de ensayo: guarda lo que recibe y responde lo que se le diga, a veces tarde. */
    private static final class TarifasDeEnsayo implements AutoCloseable {
        private final HttpServer servidor;
        final List<String> cuerpos = new CopyOnWriteArrayList<>();
        final List<String> claves = new CopyOnWriteArrayList<>();
        final List<String> rutas = new CopyOnWriteArrayList<>();
        final AtomicInteger peticiones = new AtomicInteger();
        volatile int estado = 201;
        volatile String respuesta = "{}";
        volatile long demoraMs = 0;

        TarifasDeEnsayo() {
            try {
                servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            servidor.createContext("/", intercambio -> {
                peticiones.incrementAndGet();
                rutas.add(intercambio.getRequestMethod() + " "
                        + intercambio.getRequestURI().getPath());
                claves.add(String.valueOf(intercambio.getRequestHeaders().getFirst("Idempotency-Key")));
                cuerpos.add(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                if (demoraMs > 0) {
                    try {
                        Thread.sleep(demoraMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
                byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
                intercambio.getResponseHeaders().add("Content-Type", "application/json");
                intercambio.sendResponseHeaders(estado, cuerpo.length);
                try (var salida = intercambio.getResponseBody()) {
                    salida.write(cuerpo);
                }
            });
            servidor.start();
        }

        String url() {
            return "http://127.0.0.1:" + servidor.getAddress().getPort();
        }

        TarifasDeEnsayo responde(int estado, String cuerpo) {
            this.estado = estado;
            this.respuesta = cuerpo;
            return this;
        }

        void caer() {
            servidor.stop(0);
        }

        @Override
        public void close() {
            servidor.stop(0);
        }
    }

    private static ComisionDePasanakuPorHttp contra(TarifasDeEnsayo tarifas) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(300);
        return new ComisionDePasanakuPorHttp(RestClient.builder().requestFactory(fabrica), tarifas.url(), "GENERAL");
    }

    private static Pedido pedido(String cuota, Moneda moneda) {
        return new Pedido(PERIODO, GRUPO, Dinero.de(cuota, moneda), "orden-comision:k-1");
    }

    private static JsonNode pacto() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve("contratos/pactos/aportes-tarifas-cotizar-comision.json"))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        return JSON.readTree(Files.readString(
                p.resolve("contratos/pactos/aportes-tarifas-cotizar-comision.json"), StandardCharsets.UTF_8));
    }

    private static JsonNode interaccion(JsonNode pacto, String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    // ---------------------------------------------------------------- correcto

    @Test
    @DisplayName("CORRECTO (pacto) · manda EXACTAMENTE la peticion del pacto y lee la respuesta del pacto")
    void correctoContraElPacto() throws IOException {
        JsonNode i = interaccion(pacto(), "con-comision");
        try (var tarifas =
                new TarifasDeEnsayo().responde(201, i.at("/respuesta/ejemplo").toString())) {
            var cotizacion = contra(tarifas).cotizar(pedido("500.00", Moneda.BOB));

            assertThat(cotizacion).isPresent();
            assertThat(cotizacion.get().cotizacionId().toString())
                    .isEqualTo(i.at("/respuesta/ejemplo/cotizacionId").asText());
            assertThat(cotizacion.get().comision()).isEqualTo(Dinero.de("12.50", Moneda.BOB));
            assertThat(cotizacion.get().impuesto()).isEqualTo(Dinero.de("1.63", Moneda.BOB));
            assertThat(cotizacion.get().total()).isEqualTo(Dinero.de("14.13", Moneda.BOB));
            assertThat(cotizacion.get().validaHasta().toInstant().toString()).isEqualTo("2026-12-10T12:15:00Z");

            // Lo que salio: la peticion del pacto, con la cuota como base y SIN descuento ni segmento (D21).
            assertThat(tarifas.rutas).containsExactly("POST /comisiones/cotizaciones");
            assertThat(tarifas.claves).containsExactly("orden-comision:k-1");
            JsonNode enviado = JSON.readTree(tarifas.cuerpos.get(0));
            assertThat(enviado).isEqualTo(i.at("/peticion/cuerpo"));
            assertThat(enviado.has("descuento")).isFalse();
            assertThat(enviado.has("segmentoCodigo")).isFalse();
        }
    }

    @Test
    @DisplayName("CORRECTO (pacto) · un tarifario gratuito responde en cero y es una cotizacion valida (comision cero)")
    void gratuito() throws IOException {
        JsonNode i = interaccion(pacto(), "gratuito");
        try (var tarifas =
                new TarifasDeEnsayo().responde(201, i.at("/respuesta/ejemplo").toString())) {
            var cotizacion = contra(tarifas).cotizar(pedido("500.00", Moneda.BOB));

            assertThat(cotizacion).isPresent();
            assertThat(cotizacion.get().total().esCero()).isTrue();
        }
    }

    // ---------------------------------------------------------------- limite

    @Test
    @DisplayName(
            "LIMITE · campos que tarifas agregue despues (desglose, esNueva, otros) no rompen; un 200 de reintento tambien sirve")
    void ignoraCamposDeMasYAceptaElReintento() {
        String cuerpo =
                """
                {"cotizacionId":"c8300000-0000-4000-8000-0000000000c1","campoNuevo":{"x":1},
                 "montoComision":{"monto":"0.01","moneda":"BOB","extra":"si"},
                 "montoImpuesto":{"monto":"0.00","moneda":"BOB"},"montoTotal":{"monto":"0.01","moneda":"BOB"},
                 "validaHasta":"2026-12-10T08:15:00-04:00","esNueva":false}""";
        try (var tarifas = new TarifasDeEnsayo().responde(200, cuerpo)) {
            var cotizacion = contra(tarifas).cotizar(pedido("0.10", Moneda.BOB));

            assertThat(cotizacion).isPresent();
            assertThat(cotizacion.get().total()).isEqualTo(Dinero.de("0.01", Moneda.BOB));
            // El offset se respeta: 08:15-04:00 es 12:15Z.
            assertThat(cotizacion.get().validaHasta().toInstant().toString()).isEqualTo("2026-12-10T12:15:00Z");
        }
    }

    @Test
    @DisplayName("LIMITE · un 4xx de tarifas (sin concepto 422, sin permiso 403, 404) es vacio y NO abre el circuito")
    void unCuatroXxEsUnaRespuestaDelNegocio() throws IOException {
        for (String id : List.of("sin-concepto", "sin-permiso")) {
            int estado = interaccion(pacto(), id).at("/respuesta/estado").asInt();
            try (var tarifas = new TarifasDeEnsayo().responde(estado, "{\"codigo\":\"AP-CU30-01\"}")) {
                var adaptador = contra(tarifas);
                assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                        .as(id)
                        .isEmpty();
                assertThat(adaptador.estadoDelCircuito())
                        .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.CLOSED);
            }
        }
        try (var tarifas = new TarifasDeEnsayo().responde(404, "{}")) {
            assertThat(contra(tarifas).cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
        }
    }

    // ---------------------------------------------------------------- invalido

    @Test
    @DisplayName("INVALIDO · un 5xx de tarifas es vacio (no lanza): la orden no se emite")
    void unCincoXx() {
        for (int estado : new int[] {500, 502, 503, 504}) {
            try (var tarifas = new TarifasDeEnsayo().responde(estado, "{}")) {
                var adaptador = contra(tarifas);
                assertThatCode(() -> assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                                .as("estado %s", estado)
                                .isEmpty())
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    @DisplayName(
            "INVALIDO · un cuerpo que no es una cotizacion coherente es vacio: roto, incompleto, total que no cuadra, negativo, moneda ajena o decimal mal formado")
    void cuerposIncoherentes() {
        String ok = "{\"monto\":\"%s\",\"moneda\":\"%s\"}";
        String id = "\"cotizacionId\":\"c8300000-0000-4000-8000-0000000000c2\"";
        String hasta = "\"validaHasta\":\"2026-12-10T12:15:00Z\"";
        List<String> malos = List.of(
                "esto no es json",
                "",
                "null",
                "[]",
                "{}",
                // sin total
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + "," + hasta + "}",
                // sin id
                "{\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                // sin vigencia
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "}",
                // el total no es comision + impuesto
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.13", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                // negativo
                "{" + id + ",\"montoComision\":" + ok.formatted("-1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("-1.00", "BOB") + "," + hasta
                        + "}",
                // otra moneda que la de la cuota
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "USD") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "USD") + ",\"montoTotal\":" + ok.formatted("1.00", "USD") + "," + hasta
                        + "}",
                // monedas mezcladas entre las lineas
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "USD") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                // decimal mal formado y moneda desconocida
                "{" + id + ",\"montoComision\":" + ok.formatted("uno", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB") + "," + hasta
                        + "}",
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "EUR") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "EUR") + ",\"montoTotal\":" + ok.formatted("1.00", "EUR") + "," + hasta
                        + "}",
                // vigencia ilegible
                "{" + id + ",\"montoComision\":" + ok.formatted("1.00", "BOB") + ",\"montoImpuesto\":"
                        + ok.formatted("0.00", "BOB") + ",\"montoTotal\":" + ok.formatted("1.00", "BOB")
                        + ",\"validaHasta\":\"manana\"}");
        for (String cuerpo : malos) {
            try (var tarifas = new TarifasDeEnsayo().responde(201, cuerpo)) {
                var adaptador = contra(tarifas);
                assertThatCode(() -> assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB)))
                                .as("cuerpo %s", cuerpo)
                                .isEmpty())
                        .doesNotThrowAnyException();
            }
        }
    }

    @Test
    @DisplayName("INVALIDO · un tarifas lento: el tiempo maximo corta y el resultado es vacio")
    void tarifasLento() {
        try (var tarifas = new TarifasDeEnsayo().responde(201, "{}")) {
            tarifas.demoraMs = 1500;
            long antes = System.nanoTime();

            assertThat(contra(tarifas).cotizar(pedido("500.00", Moneda.BOB))).isEmpty();

            assertThat((System.nanoTime() - antes) / 1_000_000).isLessThan(1200);
        }
    }

    @Test
    @DisplayName("INVALIDO · tarifas apagado: nadie escucha y el resultado es vacio")
    void tarifasApagado() {
        try (var tarifas = new TarifasDeEnsayo().responde(201, "{}")) {
            var adaptador = contra(tarifas);
            tarifas.caer();

            assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
        }
    }

    @Test
    @DisplayName("INVALIDO · tras una ventana de 5xx el circuito se abre y responde vacio SIN llamar")
    void circuitoAbierto() {
        try (var tarifas = new TarifasDeEnsayo().responde(503, "{}")) {
            var adaptador = contra(tarifas);
            for (int i = 0; i < 10; i++) {
                assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
            }
            assertThat(adaptador.estadoDelCircuito())
                    .isEqualTo(io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN);
            int antes = tarifas.peticiones.get();

            assertThat(adaptador.cotizar(pedido("500.00", Moneda.BOB))).isEmpty();
            assertThat(tarifas.peticiones.get()).isEqualTo(antes);
        }
    }
}
