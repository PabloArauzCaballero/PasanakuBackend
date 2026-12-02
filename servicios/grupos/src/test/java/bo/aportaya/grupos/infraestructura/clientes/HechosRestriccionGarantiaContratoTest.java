package bo.aportaya.grupos.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * R7-31 (REV-7, Media) · Prueba de contrato del LADO CONSUMIDOR: {@code grupos} contra {@code RestriccionVigente} de
 * garantía 1.5.0, donde {@code montoQueLaLevanta} pasa a {@code [string, null]}. Antes el cliente hacía
 * {@code new BigDecimal(null)} y la postulación terminaba en un 500 genérico. El cliente REAL ({@link HechosPorHttp})
 * contra un servidor HTTP del JDK que responde los ejemplos de
 * {@code src/test/resources/contratos/garantia-1.5.0-restriccion-vigente.json} (doble de contrato declarado, con su
 * procedencia). No cubre: el proceso real de garantía 1.5.0 respondiendo (su rama todavía no está integrada).
 */
class HechosRestriccionGarantiaContratoTest {

    private static final UUID USUARIO = UUID.fromString("d7310000-0000-4000-8000-0000000000a1");
    private static final ObjectMapper JSON = new ObjectMapper();

    private HttpServer servidor;
    private HechosPorHttp hechos;
    private JsonNode ejemplos;
    private final AtomicReference<String> respuesta = new AtomicReference<>("{}");

    @BeforeEach
    void levantar() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/contratos/garantia-1.5.0-restriccion-vigente.json")) {
            ejemplos = JSON.readTree(in);
        }
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/cobranza/restricciones/vigentes/" + USUARIO, intercambio -> {
            byte[] cuerpo = respuesta.get().getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(200, cuerpo.length);
            try (var salida = intercambio.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        servidor.start();
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(300));
        fabrica.setReadTimeout(Duration.ofMillis(800));
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        hechos =
                new HechosPorHttp(RestClient.builder().requestFactory(fabrica), url, url, url, url, url, url, url, url);
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private void responde(String ejemplo) {
        JsonNode cuerpo = ejemplos.path("ejemplos").path(ejemplo);
        assertThat(cuerpo.isObject()).as("ejemplo " + ejemplo).isTrue();
        respuesta.set(cuerpo.toString());
    }

    @Test
    @DisplayName("pacto · los ejemplos 1.5.0 traen los cuatro campos que el esquema exige (el de 1.4 se marca aparte)")
    void losEjemplosCumplenElEsquema() {
        for (var ejemplo : ejemplos.path("ejemplos").properties()) {
            if (ejemplo.getKey().startsWith("anterior14")) continue;
            for (JsonNode campo : ejemplos.path("esquema").path("required")) {
                assertThat(ejemplo.getValue().has(campo.asText()))
                        .as(ejemplo.getKey() + " trae " + campo.asText())
                        .isTrue();
            }
        }
    }

    @Test
    @DisplayName("correcto · deuda en una sola moneda: restringido con el monto que la levanta")
    void conMonto() {
        responde("conMontoUnaMoneda");

        var r = hechos.restriccion(USUARIO);

        assertThat(r.vigente()).isTrue();
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo("450.00");
    }

    @Test
    @DisplayName("correcto · sin restricción: libre, con monto 0.00")
    void sinRestriccion() {
        responde("sinRestriccion");

        var r = hechos.restriccion(USUARIO);

        assertThat(r.vigente()).isFalse();
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "límite · montoQueLaLevanta null (deudas en BOB y USD): restringido SIN monto, sin NPE ni suma de monedas")
    void montoNull() {
        responde("nullConVariasMonedas");

        var r = hechos.restriccion(USUARIO);

        assertThat(r.vigente()).isTrue();
        assertThat(r.montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName("límite · compatibilidad 1.4: sin moneda ni porMoneda, se lee el monto como antes")
    void anterior14() {
        responde("anterior14SinCamposNuevos");

        var r = hechos.restriccion(USUARIO);

        assertThat(r.vigente()).isTrue();
        assertThat(r.montoQueLaLevanta()).isEqualByComparingTo("120.50");
    }

    @Test
    @DisplayName("inválido · null con vigente=false (incoherente con el contrato): falla cerrado, restringido")
    void nullIncoherenteFallaCerrado() {
        responde("nullSinVigenteNiDeudas");

        var r = hechos.restriccion(USUARIO);

        assertThat(r.vigente()).isTrue();
        assertThat(r.montoQueLaLevanta()).isNull();
    }

    @Test
    @DisplayName("inválido · un monto que no es decimal: falla cerrado, restringido sin monto, sin 500")
    void montoIlegible() {
        responde("montoIlegible");

        var r = hechos.restriccion(USUARIO);

        assertThat(r.vigente()).isTrue();
        assertThat(r.montoQueLaLevanta()).isNull();
    }
}
