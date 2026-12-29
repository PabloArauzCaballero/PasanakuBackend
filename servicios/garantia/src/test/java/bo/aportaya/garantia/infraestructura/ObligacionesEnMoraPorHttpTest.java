package bo.aportaya.garantia.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Resultado;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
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
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * dec9 lote5 (H3.S1.M1) · el adaptador HTTP hacia {@code aportes} contra un servidor local REAL del JDK que sirve el
 * ejemplo del pacto {@code contratos/pactos/garantia-aportes-obligacion-para-declaracion.json}, en tres niveles: correcto
 * (la obligacion en mora), limite (404 con el codigo pactado = no existe; respuesta de otra obligacion; escala de importe distinta de 2) e
 * invalido (5xx, cuerpo ilegible, timeout, servidor caido, sin credencial). Lado CONSUMIDOR; el productor lo cubre
 * {@code ObligacionParaDeclaracionPactoWebTest} de aportes.
 */
class ObligacionesEnMoraPorHttpTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-garantia");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static JsonNode ejemplo() throws IOException {
        return respuesta("en-mora");
    }

    private static JsonNode respuesta(String interaccion) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        String archivo = "contratos/pactos/garantia-aportes-obligacion-para-declaracion.json";
        while (p != null && !Files.isRegularFile(p.resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("existe el pacto").isNotNull();
        var pacto = JSON.readTree(Files.readString(p.resolve(archivo), StandardCharsets.UTF_8));
        for (JsonNode i : pacto.get("interacciones")) {
            if (interaccion.equals(i.get("id").asText())) {
                return i.at("/respuesta/ejemplo");
            }
        }
        throw new IllegalStateException("sin interaccion " + interaccion);
    }

    private ObligacionesEnMoraPorHttp contra(int estado, String cuerpo, long demoraMs, CredencialDeServicio cred)
            throws IOException {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", intercambio -> {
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
        fabrica.setConnectTimeout(300);
        fabrica.setReadTimeout(500);
        return new ObligacionesEnMoraPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                cred);
    }

    @Test
    @DisplayName("CORRECTO · la obligacion en mora del pacto: saldo exacto, moneda, dias y la identidad de servicio")
    void correcto() throws Exception {
        JsonNode e = ejemplo();
        UUID id = UUID.fromString(e.get("obligacionId").asText());

        Resultado r = contra(200, JSON.writeValueAsString(e), 0, SERVICIO).de(id);

        assertThat(r.lectura().isPresent()).isTrue();
        assertThat(r.lectura().get().saldoPendiente().monto()).isEqualByComparingTo("790.00");
        assertThat(r.lectura().get().saldoPendiente().moneda().name()).isEqualTo("BOB");
        assertThat(r.lectura().get().diasMora()).isEqualTo(7);
        assertThat(r.lectura().get().finDeGracia()).isEqualTo("2026-12-03");
        assertThat(r.lectura().get().pagoEnProceso()).isFalse();
        assertThat(r.lectura().get().participanteId().toString())
                .isEqualTo(e.get("participanteId").asText());
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-garantia");
    }

    @Test
    @DisplayName(
            "LIMITE · el 404 con el codigo del pacto es «no existe»; la respuesta de OTRA obligacion o con escala 3 es «sin respuesta», nunca cero")
    void limite() throws Exception {
        JsonNode e = ejemplo();
        UUID id = UUID.fromString(e.get("obligacionId").asText());

        assertThat(contra(404, JSON.writeValueAsString(respuesta("inexistente")), 0, SERVICIO)
                        .de(id)
                        .inexistente())
                .isTrue();
        apagar();

        var deOtra = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        deOtra.put("obligacionId", UUID.randomUUID().toString());
        Resultado otra =
                contra(200, JSON.writeValueAsString(deOtra), 0, SERVICIO).de(id);
        assertThat(otra.lectura().isPresent()).isFalse();
        assertThat(otra.inexistente()).isFalse();
        apagar();

        var escala = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        escala.put("saldoPendiente", "790.000");
        assertThat(contra(200, JSON.writeValueAsString(escala), 0, SERVICIO)
                        .de(id)
                        .lectura()
                        .isPresent())
                .isFalse();
        apagar();

        var negativo = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        negativo.put("saldoPendiente", "-1.00");
        assertThat(contra(200, JSON.writeValueAsString(negativo), 0, SERVICIO)
                        .de(id)
                        .lectura()
                        .isPresent())
                .isFalse();
    }

    @Test
    @DisplayName(
            "LIMITE · sin el fin de la gracia, ilegible, o sin decir si hay un pago en proceso, es «sin respuesta»: nunca se lee como vencida")
    void sinElFinDeLaGracia() throws Exception {
        JsonNode e = ejemplo();
        UUID id = UUID.fromString(e.get("obligacionId").asText());
        var sin = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        sin.remove("finDeGracia");
        var ilegible = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        ilegible.put("finDeGracia", "ayer");

        var sinElPago = (com.fasterxml.jackson.databind.node.ObjectNode) e.deepCopy();
        sinElPago.remove("pagoEnProceso");

        for (JsonNode cuerpo : new JsonNode[] {sin, ilegible, sinElPago}) {
            Resultado r =
                    contra(200, JSON.writeValueAsString(cuerpo), 0, SERVICIO).de(id);
            assertThat(r.lectura().isPresent()).isFalse();
            assertThat(r.inexistente()).isFalse();
        }
    }

    @Test
    @DisplayName(
            "INVALIDO · un 404 que no es el del pacto (ruta que falta, vacio, otro codigo, ilegible) no dice «no existe»")
    void cuatrocientosCuatroAmbiguo() throws Exception {
        UUID id = UUID.randomUUID();
        for (String cuerpo : new String[] {
            "",
            "{}",
            "null",
            "[]",
            "<html>404</html>",
            "{\"codigo\":null}",
            "{\"codigo\":\"AP-VAL-05\",\"mensaje\":\"Esa ruta no existe.\"}",
            "{\"codigo\":\"AP-CU21-2\"}"
        }) {
            Resultado r = contra(404, cuerpo, 0, SERVICIO).de(id);
            assertThat(r.inexistente()).as("«%s»", cuerpo).isFalse();
            assertThat(r.lectura()).as("«%s»", cuerpo).isEmpty();
            apagar();
        }
    }

    @Test
    @DisplayName(
            "INVALIDO · 500, 403, cuerpo ilegible, timeout, sin credencial y servidor caido: sin respuesta, no «no existe»")
    void invalido() throws Exception {
        JsonNode e = ejemplo();
        UUID id = UUID.fromString(e.get("obligacionId").asText());

        for (int estado : new int[] {500, 403}) {
            Resultado r = contra(estado, "{}", 0, SERVICIO).de(id);
            assertThat(r.lectura().isPresent()).isFalse();
            assertThat(r.inexistente()).isFalse();
            apagar();
        }
        assertThat(contra(200, "no es json", 0, SERVICIO).de(id).lectura().isPresent())
                .isFalse();
        apagar();
        assertThat(contra(200, JSON.writeValueAsString(e), 2500, SERVICIO)
                        .de(id)
                        .lectura()
                        .isPresent())
                .isFalse();
        apagar();
        assertThat(contra(200, JSON.writeValueAsString(e), 0, CredencialDeServicio.ninguna())
                        .de(id)
                        .lectura()
                        .isPresent())
                .isFalse();
        apagar();
        var caido = contra(200, JSON.writeValueAsString(e), 0, SERVICIO);
        apagar();
        Resultado r = caido.de(id);
        assertThat(r.lectura().isPresent()).isFalse();
        assertThat(r.inexistente()).isFalse();
    }
}
