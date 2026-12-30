package bo.aportaya.cumplimiento.cribados.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.FuentesDelCribado.NoDisponible;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado;
import bo.aportaya.plataforma.dominio.DocumentoNormalizado.Comparacion;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Condicion 125 · la mitad CONSUMIDORA de los pactos con identidad y kyc: los adaptadores reales, por HTTP, contra un servidor que
 * solo contesta lo que dice el pacto y a quien se identifica como cumplimiento. Datos sinteticos.
 */
class FuentesDelCribadoPactoContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String CON_IDENTIDAD = "cumplimiento-identidad-personas-para-cribado.json";
    private static final String CON_KYC = "cumplimiento-kyc-documentos-de-listas.json";
    private static final UUID ANA = UUID.fromString("e1250000-0000-4000-8000-000000000011");
    private static final UUID BETO = UUID.fromString("e1250000-0000-4000-8000-000000000012");

    private record Respuesta(int estado, String cuerpo) {}

    private final List<JsonNode> recibidos = Collections.synchronizedList(new ArrayList<>());
    private HttpServer servidor;

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private String levantar(Function<JsonNode, Respuesta> contesta) throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", x -> {
            JsonNode cuerpo = JSON.readTree(x.getRequestBody());
            recibidos.add(cuerpo);
            boolean conCredencial =
                    "Bearer token-de-servicio".equals(x.getRequestHeaders().getFirst("Authorization"));
            var pedido = JSON.createObjectNode()
                    .put("ruta", x.getRequestURI().getPath())
                    .set("cuerpo", cuerpo);
            var r = conCredencial ? contesta.apply(pedido) : new Respuesta(401, "{}");
            byte[] bytes = r.cuerpo().getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(r.estado(), bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        servidor.start();
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    /** Contesta la interaccion del pacto con ESE pedido exacto; cualquier otro es 400. */
    private static Function<JsonNode, Respuesta> pacto(String archivo) throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve("contratos/pactos").resolve(archivo))) {
            p = p.getParent();
        }
        assertThat(p).as("el pacto existe").isNotNull();
        JsonNode pacto =
                JSON.readTree(p.resolve("contratos/pactos").resolve(archivo).toFile());
        return pedido -> {
            for (JsonNode i : pacto.path("interacciones")) {
                if (i.at("/peticion/ruta").equals(pedido.path("ruta"))
                        && i.at("/peticion/identidad").asText().equals("SERVICIO_CUMPLIMIENTO")
                        && i.at("/peticion/ejemplo").equals(pedido.path("cuerpo"))) {
                    return new Respuesta(
                            i.at("/respuesta/estado").asInt(),
                            i.at("/respuesta/ejemplo").toString());
                }
            }
            return new Respuesta(400, "{}");
        };
    }

    private static RestClient.Builder cliente() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return RestClient.builder().requestFactory(fabrica);
    }

    private static PersonasDeIdentidad identidad(String url, CredencialDeServicio credencial) {
        return new ConfiguracionDeFuentesDelCribado()
                .personasDeIdentidad(cliente(), url, ConfiguracionDeCircuito.porOmision(), credencial, "+59170000000");
    }

    private static DocumentosEnKyc kyc(String url, CredencialDeServicio credencial) {
        return new ConfiguracionDeFuentesDelCribado()
                .documentosEnKyc(cliente(), url, ConfiguracionDeCircuito.porOmision(), credencial, "+59170000000");
    }

    private static CredencialDeServicio propia() {
        return CredencialDeServicio.fija("token-de-servicio");
    }

    @Test
    @DisplayName("pacto con identidad · correcto y limite: una pagina, una persona, y una que no existe")
    void conIdentidad() throws IOException {
        var identidad = identidad(levantar(pacto(CON_IDENTIDAD)), propia());
        assertThat(identidad.configurada()).isTrue();
        var pagina = identidad.despuesDe(Optional.of(UUID.fromString("e1250000-0000-4000-8000-000000000010")), 2);
        assertThat(pagina).extracting(PersonasDeIdentidad.Persona::usuarioId).containsExactly(ANA, BETO);
        assertThat(pagina.getFirst().nombreCompleto()).isEqualTo("Ana Sintetica");
        assertThat(pagina.getFirst().nacimiento()).contains(LocalDate.of(1990, 1, 2));
        assertThat(pagina.getLast().nacimiento()).isEmpty();
        assertThat(identidad.de(List.of(BETO))).singleElement().isEqualTo(pagina.getLast());
        assertThat(identidad.de(List.of(UUID.fromString("e1250000-0000-4000-8000-000000000099"))))
                .isEmpty();
    }

    @Test
    @DisplayName("pacto con kyc · correcto y limite: quienes coinciden, nadie, y quienes no se pueden comparar")
    void conKyc() throws IOException {
        var kyc = kyc(levantar(pacto(CON_KYC)), propia());
        assertThat(kyc.configurado()).isTrue();
        assertThat(kyc.informaLaPrimeraAprobacion()).isTrue();
        // El vacio no se manda y las posiciones siguen siendo las de la lista entera.
        assertThat(kyc.coincidencias(List.of(
                        DocumentoNormalizado.de(""),
                        DocumentoNormalizado.de("1.234.567 LP"),
                        DocumentoNormalizado.de("7654321"))))
                .containsExactly(
                        new DocumentosEnKyc.Coincidencia(1, ANA, Comparacion.IGUAL),
                        new DocumentosEnKyc.Coincidencia(2, BETO, Comparacion.MISMO_NUMERO));
        assertThat(kyc.coincidencias(List.of(DocumentoNormalizado.de("5555555-1A"))))
                .isEmpty();
        assertThat(kyc.sinComparar(List.of(ANA, BETO))).containsExactly(BETO);
    }

    @Test
    @DisplayName("limite: mas de doscientos van en varios pedidos y cada posicion vuelve a su lugar")
    void enTandas() throws IOException {
        var kyc = kyc(
                levantar(p -> new Respuesta(
                        200,
                        "{\"coincidencias\":[{\"posicion\":0,\"usuarioId\":\"" + ANA
                                + "\",\"comparacion\":\"IGUAL\"}]}")),
                propia());
        var muchos = java.util.stream.IntStream.range(0, 401)
                .mapToObj(i -> DocumentoNormalizado.de(String.valueOf(1_000_000 + i)))
                .toList();
        assertThat(kyc.coincidencias(muchos))
                .extracting(DocumentosEnKyc.Coincidencia::posicion)
                .containsExactly(0, 200, 400);
        assertThat(recibidos).extracting(c -> c.path("documentos").size()).containsExactly(200, 200, 1);
    }

    @Test
    @DisplayName("invalido: sin credencial, con un error, o con una respuesta fuera de contrato, no esta disponible")
    void nuncaLimpio() throws IOException {
        var sinCuenta = CredencialDeServicio.fija("");
        for (Respuesta mala : List.of(
                new Respuesta(500, "{}"),
                new Respuesta(503, "{\"codigo\":\"AP-CU143-17\"}"),
                new Respuesta(403, "{}"),
                new Respuesta(200, "{}"),
                new Respuesta(200, "no es json"),
                new Respuesta(
                        200,
                        "{\"coincidencias\":[{\"posicion\":7,\"usuarioId\":\"" + ANA
                                + "\",\"comparacion\":\"IGUAL\"}],\"usuarioIds\":[\"" + BETO
                                + "\"],\"personas\":[{\"usuarioId\":\"" + BETO + "\"}]}"))) {
            String url = levantar(p -> mala);
            falla(() -> identidad(url, propia()).despuesDe(Optional.empty(), 10));
            falla(() -> identidad(url, propia()).de(List.of(ANA)));
            falla(() -> kyc(url, propia()).coincidencias(List.of(DocumentoNormalizado.de("1234567"))));
            falla(() -> kyc(url, propia()).sinComparar(List.of(ANA)));
        }
        String url = levantar(pacto(CON_KYC));
        recibidos.clear();
        falla(() -> kyc(url, sinCuenta).sinComparar(List.of(ANA)));
        assertThat(recibidos).as("sin credencial no sale nada").isEmpty();
    }

    @Test
    @DisplayName("que a kyc le falte la clave se distingue de que no conteste un rato: solo lo primero impide encender")
    void sinClave() throws IOException {
        assertThat(kyc(levantar(p -> new Respuesta(200, "{\"usuarioIds\":[]}")), propia())
                        .puedeComparar())
                .isTrue();
        assertThat(kyc(levantar(p -> new Respuesta(503, "{\"codigo\":\"AP-CU143-17\"}")), propia())
                        .puedeComparar())
                .isFalse();
        assertThat(kyc(levantar(p -> new Respuesta(503, "{}")), propia()).puedeComparar())
                .isTrue();
    }

    @Test
    @DisplayName("invalido: una pagina desordenada o por otra persona no se acepta, porque saltearia a alguien")
    void paginaDesordenada() throws IOException {
        String fila = "{\"usuarioId\":\"%s\",\"nombreCompleto\":\"Alguien\"}";
        String url = levantar(
                p -> new Respuesta(200, "{\"personas\":[" + fila.formatted(BETO) + "," + fila.formatted(ANA) + "]}"));
        falla(() -> identidad(url, propia()).despuesDe(Optional.empty(), 10));
        falla(() -> identidad(url, propia()).de(List.of(ANA)));
    }

    private static void falla(org.assertj.core.api.ThrowableAssert.ThrowingCallable acto) {
        assertThatThrownBy(acto).isInstanceOf(NoDisponible.class).hasMessageNotContainingAny("1234567", "e1250000");
    }
}
