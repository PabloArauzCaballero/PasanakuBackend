package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.OPEN;
import static org.assertj.core.api.Assertions.assertThat;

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
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * F4.L5.M52 · la mitad CONSUMIDORA de los pactos {@code transparencia-nucleo-financiero-hechos-del-grupo} y
 * {@code transparencia-aportes-excepciones-del-grupo}: el adaptador REAL contra dos servidores HTTP de verdad que
 * responden los ejemplos de los pactos, en tres niveles (correcto, limite, invalido) mas la caida de cada dueno. Todo lo
 * que no es una respuesta valida es VACIO: CU-72 no sella. Las mitades productoras estan en
 * {@code HechosDelGrupoPactoWebTest} (nucleo-financiero) y {@code ExcepcionesDelGrupoPactoWebTest} (aportes).
 */
class HechosDelMayorPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-transparencia");
    private static final OffsetDateTime DESDE = OffsetDateTime.parse("2026-12-01T00:00:00Z");
    private static final OffsetDateTime HASTA = OffsetDateTime.parse("2026-12-31T00:00:00Z");
    private static final UUID CON_ASIENTOS = UUID.fromString("f7200000-0000-4000-8000-000000000001");
    private static final UUID SIN_ASIENTOS = UUID.fromString("f7200000-0000-4000-8000-000000000002");

    /** Un dueno doblado: lo que responde, cuanto tarda y lo que vio llegar. */
    private static final class Duenio {
        HttpServer servidor;
        volatile int estado = 200;
        volatile String cuerpo = "{}";
        volatile long demoraMs = 0;
        final AtomicReference<String> autorizacion = new AtomicReference<>();
        final AtomicReference<String> consulta = new AtomicReference<>();
        final AtomicInteger peticiones = new AtomicInteger();

        void arrancar() throws IOException {
            servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            servidor.createContext("/", intercambio -> {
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
        }

        String url() {
            return "http://127.0.0.1:" + servidor.getAddress().getPort();
        }

        void apagar() {
            if (servidor != null) {
                servidor.stop(0);
                servidor = null;
            }
        }
    }

    private final Duenio mayor = new Duenio();
    private final Duenio aportes = new Duenio();

    @AfterEach
    void apagar() {
        mayor.apagar();
        aportes.apagar();
    }

    private static JsonNode pacto(String nombre) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String ruta = "contratos/pactos/" + nombre + ".json";
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto " + nombre + " existe").isNotNull();
        return JSON.readTree(Files.readString(p.resolve(ruta), StandardCharsets.UTF_8));
    }

    private static String ejemplo(String pacto, String interaccion) throws IOException {
        for (JsonNode i : pacto(pacto).path("interacciones")) {
            if (interaccion.equals(i.path("id").asText())) {
                return i.at("/respuesta/ejemplo").toString();
            }
        }
        throw new IllegalStateException("el pacto " + pacto + " no tiene " + interaccion);
    }

    private HechosDelMayorPorHttp adaptador(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito)
            throws IOException {
        mayor.apagar();
        aportes.apagar();
        mayor.arrancar();
        aportes.arrancar();
        return construir(credencial, circuito);
    }

    private HechosDelMayorPorHttp construir(CredencialDeServicio credencial, ConfiguracionDeCircuito circuito) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new HechosDelMayorPorHttp(
                RestClient.builder().requestFactory(fabrica), mayor.url(), aportes.url(), circuito, credencial);
    }

    private static final String NOMBRE_HECHOS = "transparencia-nucleo-financiero-hechos-del-grupo";
    private static final String NOMBRE_EXCEPCIONES = "transparencia-aportes-excepciones-del-grupo";

    @Test
    @DisplayName(
            "CORRECTO · los ejemplos de los dos pactos dan los hechos del mayor y 2 excepciones; va la identidad de servicio")
    void correcto() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");

        var periodo = a.de(CON_ASIENTOS, DESDE, HASTA).orElseThrow();

        assertThat(periodo.excepcionesDeConciliacionAbiertas()).isEqualTo(2);
        assertThat(periodo.hechos()).singleElement().satisfies(h -> {
            assertThat(h.tipoEntidad()).isEqualTo("PAGO");
            assertThat(h.entidadId()).isEqualTo(UUID.fromString("f7200000-0000-4000-8000-0000000000b1"));
            assertThat(h.campos())
                    .containsEntry("numero", "101")
                    .containsEntry("debe.BOB", "500.00")
                    .containsEntry("haber.BOB", "500.00");
            assertThat(h.ocurridoEn()).isEqualTo(OffsetDateTime.parse("2026-12-05T15:00:00Z"));
        });
        assertThat(mayor.autorizacion.get()).isEqualTo("Bearer token-de-servicio-transparencia");
        assertThat(aportes.autorizacion.get()).isEqualTo("Bearer token-de-servicio-transparencia");
        // El cliente codifica ':' (%3A): lo que cuenta es lo que el dueno decodifica.
        var enviada = java.net.URLDecoder.decode(mayor.consulta.get(), StandardCharsets.UTF_8);
        assertThat(enviada).isEqualTo("desde=2026-12-01T00:00Z&hasta=2026-12-31T00:00Z");
        assertThat(java.net.URLDecoder.decode(aportes.consulta.get(), StandardCharsets.UTF_8))
                .isEqualTo(enviada);
    }

    @Test
    @DisplayName(
            "LIMITE · un grupo sin asientos ni excepciones es una respuesta valida (lista vacia, 0): decide quien sella")
    void limite() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "sin-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "sin-excepciones");

        var periodo = a.de(SIN_ASIENTOS, DESDE, HASTA).orElseThrow();

        assertThat(periodo.hechos()).isEmpty();
        assertThat(periodo.excepcionesDeConciliacionAbiertas()).isZero();
    }

    @Test
    @DisplayName(
            "INVALIDO · 403, 404, 500, JSON roto, otro grupo, otro periodo, hecho mal formado, abiertas negativas → vacio")
    void invalidos() throws Exception {
        var a = adaptador(SERVICIO, ConfiguracionDeCircuito.porOmision());
        String hechos = ejemplo(NOMBRE_HECHOS, "con-asientos");
        String excepciones = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");
        aportes.cuerpo = excepciones;

        for (int estado : new int[] {403, 404, 500}) {
            mayor.estado = estado;
            mayor.cuerpo = "{}";
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("mayor " + estado).isEmpty();
        }
        mayor.estado = 200;
        for (String malo : java.util.List.of(
                "no es json",
                hechos.replace("f7200000-0000-4000-8000-000000000001", "f7200000-0000-4000-8000-0000000000ff"),
                hechos.replace("2026-12-31T00:00:00Z", "2026-12-30T00:00:00Z"),
                hechos.replace("\"entidadId\":\"f7200000-0000-4000-8000-0000000000b1\"", "\"entidadId\":\"x\""),
                hechos.replace("\"debe.BOB\":\"500.00\"", "\"debe.BOB\":500"),
                hechos.replace("\"hechos\":[", "\"hechos\":{\"a\":["))) {
            mayor.cuerpo = malo;
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as(malo).isEmpty();
        }

        mayor.cuerpo = hechos;
        for (String malo : java.util.List.of(
                excepciones.replace("\"abiertas\":2", "\"abiertas\":-1"),
                excepciones.replace("\"abiertas\":2", "\"abiertas\":\"2\""),
                excepciones.replace("f7200000-0000-4000-8000-000000000001", "f7200000-0000-4000-8000-0000000000ff"),
                "{}")) {
            aportes.cuerpo = malo;
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as(malo).isEmpty();
        }
        aportes.cuerpo = excepciones;
        aportes.estado = 503;
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("aportes 503").isEmpty();
    }

    @Test
    @DisplayName("INVALIDO · sin credencial no se llama a nadie; un dueno lento (mas que el timeout) → vacio")
    void sinCredencialYLento() throws Exception {
        var sin = adaptador(CredencialDeServicio.ninguna(), ConfiguracionDeCircuito.porOmision());
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");
        assertThat(sin.de(CON_ASIENTOS, DESDE, HASTA)).isEmpty();
        assertThat(mayor.peticiones.get() + aportes.peticiones.get()).isZero();

        var a = construir(SERVICIO, ConfiguracionDeCircuito.porOmision());
        aportes.demoraMs = 1500;
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("aportes lento").isEmpty();
        aportes.demoraMs = 0;
        mayor.demoraMs = 1500;
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).as("mayor lento").isEmpty();
    }

    @Test
    @DisplayName("CAIDA · con el mayor apagado → vacio y tras la ventana su circuito abre; con aportes apagado tambien")
    void caida() throws Exception {
        var a = adaptador(SERVICIO, new ConfiguracionDeCircuito(4, 50, Duration.ofSeconds(30), 1));
        mayor.cuerpo = ejemplo(NOMBRE_HECHOS, "con-asientos");
        aportes.cuerpo = ejemplo(NOMBRE_EXCEPCIONES, "con-excepciones");
        assertThat(a.de(CON_ASIENTOS, DESDE, HASTA)).isPresent();

        aportes.apagar();
        for (int i = 0; i < 4; i++) {
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA))
                    .as("llamada %s con aportes apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuitoDeAportes()).isEqualTo(OPEN);

        mayor.apagar();
        for (int i = 0; i < 4; i++) {
            assertThat(a.de(CON_ASIENTOS, DESDE, HASTA))
                    .as("llamada %s con el mayor apagado", i)
                    .isEmpty();
        }
        assertThat(a.estadoDelCircuitoDelMayor()).isEqualTo(OPEN);
    }
}
