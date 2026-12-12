package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.puertos.RegistroDeParametros.ParametroSinCargar;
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
 * F3.S8.M2 · el lado CONSUMIDOR del contrato {@code GET /tarifas/parametros/{codigo}/vigente} contra un servidor local
 * REAL (doble declarado de tarifas, regla 65), en tres niveles. El lado productor lo cubre {@code ParametrosWebTest}
 * de tarifas con el mismo JSON. Falla cerrado: nunca un valor por defecto.
 */
class RegistroDeParametrosPorHttpTest {

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-garantia");

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private RegistroDeParametrosPorHttp contra(int estado, String cuerpo, long demoraMs, CredencialDeServicio c)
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
        return new RegistroDeParametrosPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                c);
    }

    private static final String DOS_NIVELES =
            """
            [{"id":"c1320000-0000-4000-8000-000000000001","codigo":"APORTE_FONDO_GRUPO","nivel":"NIVEL-INICIAL",
              "valor":"2.000000","moneda":null,"vigenteDesde":"2026-12-01T00:00:00Z","estado":"APROBADA"},
             {"id":"c1320000-0000-4000-8000-000000000002","codigo":"APORTE_FONDO_GRUPO","nivel":"NIVEL-ALTO",
              "valor":"1.500000","moneda":null,"vigenteDesde":"2026-12-01T00:00:00Z","estado":"APROBADA"}]
            """;

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /** El ejemplo de una interaccion del pacto {@code contratos/pactos/garantia-tarifas-parametro-vigente.json}. */
    private static String ejemploDelPacto(String id) throws IOException {
        java.nio.file.Path p = java.nio.file.Path.of("").toAbsolutePath();
        while (p != null
                && !java.nio.file.Files.isRegularFile(
                        p.resolve("contratos/pactos/garantia-tarifas-parametro-vigente.json"))) {
            p = p.getParent();
        }
        assertThat(p).as("existe el pacto").isNotNull();
        var pacto = JSON.readTree(java.nio.file.Files.readString(
                p.resolve("contratos/pactos/garantia-tarifas-parametro-vigente.json"), StandardCharsets.UTF_8));
        for (var i : pacto.get("interacciones")) {
            if (id.equals(i.get("id").asText())) {
                return JSON.writeValueAsString(i.get("respuesta").get("ejemplo"));
            }
        }
        throw new IllegalStateException("sin interaccion " + id);
    }

    @Test
    @DisplayName("CORRECTO · el ejemplo del pacto con tarifas se entiende: dos niveles con su valor exacto")
    void ejemploDelPactoCorrecto() throws Exception {
        var v = contra(200, ejemploDelPacto("dos-niveles"), 0, SERVICIO).vigentes("APORTE_FONDO_GRUPO");
        assertThat(v).extracting(x -> x.nivel()).containsExactly("NIVEL-INICIAL", "NIVEL-ALTO");
        assertThat(v.get(1).valor()).isEqualByComparingTo("1.5");
    }

    @Test
    @DisplayName(
            "CORRECTO · dos niveles vigentes: valores exactos, y viaja la identidad de SERVICIO, no un token de sesion")
    void correcto() throws Exception {
        var v = contra(200, DOS_NIVELES, 0, SERVICIO).vigentes("APORTE_FONDO_GRUPO");
        assertThat(v).hasSize(2);
        assertThat(v.get(0).nivel()).isEqualTo("NIVEL-INICIAL");
        assertThat(v.get(0).valor()).isEqualByComparingTo("2.00");
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-garantia");
    }

    @Test
    @DisplayName("LIMITE · un valor en cero es un valor; una lista vacia NO es un valor y falla cerrado")
    void limite() throws Exception {
        var cero = contra(
                        200,
                        "[{\"id\":\"c1320000-0000-4000-8000-000000000003\",\"codigo\":\"DIAS_DE_GRACIA\","
                                + "\"valor\":\"0\",\"vigenteDesde\":\"2026-12-01T00:00:00Z\",\"estado\":\"APROBADA\"}]",
                        0,
                        SERVICIO)
                .vigentes("DIAS_DE_GRACIA");
        assertThat(cero.get(0).valor()).isEqualByComparingTo("0");
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, "[]", 0, SERVICIO).vigentes("DIAS_DE_GRACIA"))
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("DIAS_DE_GRACIA");
    }

    @Test
    @DisplayName(
            "INVALIDO · 422 sin cargar, 500, cuerpo ilegible, valor no decimal, lentitud y sin credencial: fallan cerrado")
    void invalido() throws Exception {
        assertThatThrownBy(() ->
                        contra(422, "{\"codigo\":\"AP-CU132-06\"}", 0, SERVICIO).vigentes("TASA_DE_RECARGO"))
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("TASA_DE_RECARGO");
        servidor.stop(0);
        assertThatThrownBy(() -> contra(500, "", 0, SERVICIO).vigentes("TASA_DE_RECARGO"))
                .isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, "<html>", 0, SERVICIO).vigentes("TASA_DE_RECARGO"))
                .isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        assertThatThrownBy(() -> contra(
                                200,
                                "[{\"id\":\"c1320000-0000-4000-8000-000000000004\",\"codigo\":\"TASA_DE_RECARGO\","
                                        + "\"valor\":\"mucho\",\"vigenteDesde\":\"2026-12-01T00:00:00Z\",\"estado\":\"APROBADA\"}]",
                                0,
                                SERVICIO)
                        .vigentes("TASA_DE_RECARGO"))
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("decimal");
        servidor.stop(0);
        assertThatThrownBy(() -> contra(200, DOS_NIVELES, 2000, SERVICIO).vigentes("APORTE_FONDO_GRUPO"))
                .isInstanceOf(ParametroSinCargar.class);
        servidor.stop(0);
        var sinCredencial = contra(200, DOS_NIVELES, 0, java.util.Optional::empty);
        autorizacion.set(null);
        assertThatThrownBy(() -> sinCredencial.vigentes("APORTE_FONDO_GRUPO"))
                .isInstanceOf(ParametroSinCargar.class)
                .hasMessageContaining("credencial");
        assertThat(autorizacion.get()).as("sin credencial no sale la peticion").isNull();
    }
}
