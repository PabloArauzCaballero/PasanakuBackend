package bo.aportaya.entregas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.dominio.puertos.EnfriamientoDeCuentas.ParametroSinCargar;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * F3.S8.M2 · el lado CONSUMIDOR del contrato {@code GET /tarifas/parametros/ENFRIAMIENTO_DE_CUENTA_DESTINO/vigente} contra un servidor local
 * REAL (doble declarado de tarifas, regla 65), en tres niveles. El lado productor lo cubre {@code ParametrosWebTest}
 * de tarifas con el mismo JSON. Falla cerrado: nunca un valor por defecto.
 */
class EnfriamientoDeCuentasPorRegistroTest {

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-entregas");

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private EnfriamientoDeCuentasPorRegistro contra(int estado, String cuerpo, long demoraMs, CredencialDeServicio c)
            throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/tarifas/parametros/", intercambio -> {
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
        return new EnfriamientoDeCuentasPorRegistro(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                c);
    }

    private static String version(String valor) {
        return "[{\"id\":\"c1320000-0000-4000-8000-000000000009\",\"codigo\":\"ENFRIAMIENTO_DE_CUENTA_DESTINO\","
                + "\"valor\":\"" + valor + "\",\"vigenteDesde\":\"2026-12-01T00:00:00Z\",\"estado\":\"APROBADA\"}]";
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /** El ejemplo de una interaccion del pacto {@code contratos/pactos/entregas-tarifas-parametro-vigente.json}. */
    private static String ejemploDelPacto(String id) throws IOException {
        java.nio.file.Path p = java.nio.file.Path.of("").toAbsolutePath();
        while (p != null
                && !java.nio.file.Files.isRegularFile(
                        p.resolve("contratos/pactos/entregas-tarifas-parametro-vigente.json"))) {
            p = p.getParent();
        }
        assertThat(p).as("existe el pacto").isNotNull();
        var pacto = JSON.readTree(java.nio.file.Files.readString(
                p.resolve("contratos/pactos/entregas-tarifas-parametro-vigente.json"), StandardCharsets.UTF_8));
        for (var i : pacto.get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return JSON.writeValueAsString(i.get("respuesta").get("ejemplo"));
            }
        }
        throw new IllegalStateException("sin interaccion " + id);
    }

    @Test
    @DisplayName("CORRECTO · el ejemplo del pacto con tarifas se entiende: 1 dia son 24 h")
    void ejemploDelPactoCorrecto() throws Exception {
        assertThat(contra(200, ejemploDelPacto("un-valor"), 0, SERVICIO).vigente())
                .isEqualTo(java.time.Duration.ofHours(24));
    }

    @Test
    @DisplayName("CORRECTO · 1 dia son 24 h, y viaja la identidad de SERVICIO, no un token de sesion")
    void correcto() throws Exception {
        assertThat(contra(200, version("1.000000"), 0, SERVICIO).vigente()).isEqualTo(java.time.Duration.ofHours(24));
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-entregas");
    }

    @Test
    @DisplayName("LIMITE · 0.5 dias son 12 h exactas; la fraccion minima representable no se redondea a cero")
    void limite() throws Exception {
        assertThat(contra(200, version("0.5"), 0, SERVICIO).vigente()).isEqualTo(java.time.Duration.ofHours(12));
        servidor.stop(0);
        assertThat(contra(200, version("0.000012"), 0, SERVICIO).vigente()).isEqualTo(java.time.Duration.ofSeconds(1));
    }

    @Test
    @DisplayName(
            "INVALIDO · 422 sin cargar, 500, lista vacia, ilegible, cero o negativo, lentitud y sin credencial: fallan cerrado")
    void invalido() throws Exception {
        assertThatThrownBy(() ->
                        contra(422, "{\"codigo\":\"AP-CU132-06\"}", 0, SERVICIO).vigente())
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("ENFRIAMIENTO_DE_CUENTA_DESTINO");
        servidor.stop(0);
        assertThatThrownBy(() -> contra(500, "", 0, SERVICIO).vigente()).isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, "[]", 0, SERVICIO).vigente()).isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, "<html>", 0, SERVICIO).vigente()).isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, version("mucho"), 0, SERVICIO).vigente())
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("decimal");
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, version("0"), 0, SERVICIO).vigente())
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("positivo");
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, version("-1"), 0, SERVICIO).vigente())
                .isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, version("1"), 2000, SERVICIO).vigente())
                .isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        var sinCredencial = contra(200, version("1"), 0, java.util.Optional::empty);
        autorizacion.set(null);
        assertThatThrownBy(sinCredencial::vigente)
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("credencial");
        assertThat(autorizacion.get()).as("sin credencial no sale la peticion").isNull();
    }
}
