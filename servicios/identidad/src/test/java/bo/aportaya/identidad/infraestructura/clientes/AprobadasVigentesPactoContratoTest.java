package bo.aportaya.identidad.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.identidad.dominio.puertos.AprobadasEnKyc.Aprobada;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EmisorParaKyc;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * La mitad CONSUMIDORA del pacto {@code contratos/pactos/identidad-kyc-aprobadas-vigentes.json}: el cliente REAL
 * ({@link KycPorHttp}) contra un servidor HTTP del JDK que responde lo que dice el pacto. Es un doble declarado: el
 * proceso real de kyc no esta cubierto aca.
 */
class AprobadasVigentesPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String PACTO = "contratos/pactos/identidad-kyc-aprobadas-vigentes.json";

    private HttpServer servidor;
    private JsonNode pacto;
    private volatile int estado;
    private volatile String respuesta;
    private volatile String ruta;
    private volatile String autorizacion;
    private volatile JsonNode pedido;

    @BeforeEach
    void levantar() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(PACTO))) {
            p = p.getParent();
        }
        pacto = JSON.readTree(Files.readString(p.resolve(PACTO), StandardCharsets.UTF_8));
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", e -> {
            ruta = e.getRequestMethod() + " " + e.getRequestURI().getPath();
            autorizacion = e.getRequestHeaders().getFirst("Authorization");
            pedido = JSON.readTree(e.getRequestBody().readAllBytes());
            byte[] raw = respuesta.getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().add("Content-Type", "application/json");
            e.sendResponseHeaders(estado, raw.length);
            e.getResponseBody().write(raw);
            e.close();
        });
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private KycPorHttp cliente() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(500));
        fabrica.setReadTimeout(Duration.ofSeconds(2));
        return new KycPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                new EmisorParaKyc(new EmisorDeAcceso("", "")));
    }

    private JsonNode interaccion(String id) {
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                estado = i.at("/respuesta/estado").asInt();
                respuesta = i.at("/respuesta/ejemplo").toString();
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private static List<UUID> pedidas(JsonNode i) {
        List<UUID> ids = new ArrayList<>();
        i.at("/peticion/ejemplo/usuarioIds").forEach(n -> ids.add(UUID.fromString(n.asText())));
        return ids;
    }

    @Test
    @DisplayName("pacto · correcto: pide lo del pacto, firma como SERVICIO_IDENTIDAD y lee la aprobada")
    void correcto() throws Exception {
        JsonNode i = interaccion("una-de-dos");

        assertThat(cliente().aprobadasVigentes(pedidas(i)))
                .containsExactly(new Aprobada(
                        UUID.fromString("f1650000-0000-4000-8000-000000000101"),
                        UUID.fromString("f1650000-0000-4000-8000-000000000001"),
                        "COMPLETO",
                        UUID.fromString("f1650000-0000-4000-8000-000000000201")));

        assertThat(ruta).isEqualTo("POST " + i.at("/peticion/ruta").asText());
        assertThat(pedido).isEqualTo(i.at("/peticion/ejemplo"));
        assertThat(SignedJWT.parse(autorizacion.substring("Bearer ".length()))
                        .getJWTClaimsSet()
                        .getStringClaim("rol"))
                .isEqualTo("SERVICIO_IDENTIDAD");
    }

    @Test
    @DisplayName("pacto · limite: ninguna aprobada es una lista vacia, no un error")
    void ninguna() {
        assertThat(cliente().aprobadasVigentes(pedidas(interaccion("ninguna")))).isEmpty();
    }

    @Test
    @DisplayName("pacto · rechaza: un 403, un 500 o un cuerpo sin la lista cortan; nunca se leen como «ninguna»")
    void noRespondio() {
        List<UUID> ids = pedidas(interaccion("otra-identidad"));
        assertThatThrownBy(() -> cliente().aprobadasVigentes(ids)).isInstanceOf(ErrorDeNegocio.class);

        estado = 500;
        assertThatThrownBy(() -> cliente().aprobadasVigentes(ids)).isInstanceOf(ErrorDeNegocio.class);

        estado = 200;
        respuesta = "{}";
        assertThatThrownBy(() -> cliente().aprobadasVigentes(ids)).isInstanceOf(ErrorDeNegocio.class);
    }
}
