package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.socios.dominio.DocumentosEnKyc.Comparacion;
import bo.aportaya.publicidad.socios.infraestructura.DocumentosEnKycPorHttp;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.Yaml;

/**
 * Condicion 190 · la mitad CONSUMIDORA de {@code contratos/pactos/publicidad-kyc-comparar-documento.json}: el cliente real contra
 * un servidor HTTP que responde el pacto, y el pacto contra el {@code kyc.yaml} real. La productora es {@code
 * ComparacionDeDocumentoPactoWebTest} de kyc.
 */
class DocumentosEnKycPorHttpContratoTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");
    private static final UUID PERSONA = UUID.fromString("f7000000-0000-4000-8000-000000000201");

    private static Path desdeLaRaiz(String ruta) {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isRegularFile(p.resolve(ruta))) {
            p = p.getParent();
        }
        assertThat(p).as(ruta).isNotNull();
        return p.resolve(ruta);
    }

    private static JsonNode interaccion(String id) throws Exception {
        var pacto =
                JSON.readTree(Files.readString(desdeLaRaiz("contratos/pactos/publicidad-kyc-comparar-documento.json")));
        for (JsonNode i : pacto.path("interacciones")) {
            if (id.equals(i.path("id").asText())) {
                return i;
            }
        }
        throw new IllegalStateException("el pacto no tiene la interaccion " + id);
    }

    private static DocumentosEnKycPorHttp cliente(String url, CredencialDeServicio credencial) {
        return new DocumentosEnKycPorHttp(
                ServidorHttpDePrueba.cliente(), url, ConfiguracionDeCircuito.porOmision(), credencial);
    }

    private static List<String> documentos(int cuantos) {
        return IntStream.range(0, cuantos).mapToObj(n -> "10000" + (100 + n)).toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"igual", "mismo-numero", "distinto", "sin-comparar"})
    @DisplayName("correcto: manda el cuerpo del pacto con la identidad de servicio y entiende cada resultado")
    void cumpleElPacto(String id) throws Exception {
        JsonNode i = interaccion(id);
        List<String> documentos = new ArrayList<>();
        i.at("/peticion/ejemplo/documentos").forEach(d -> documentos.add(d.asText()));
        try (var s = new ServidorHttpDePrueba(
                i.at("/respuesta/estado").asInt(), i.at("/respuesta/ejemplo").toString(), 0)) {
            var r = cliente(s.url(), SERVICIO).comparar(PERSONA, documentos);
            assertThat(r)
                    .contains(Comparacion.valueOf(
                            i.at("/respuesta/ejemplo/resultado").asText()));
            assertThat(s.ruta.get()).isEqualTo(i.at("/peticion/ruta").asText());
            assertThat(s.autorizacion.get()).isEqualTo("Bearer token-de-servicio-publicidad");
            assertThat(JSON.readTree(s.cuerpoRecibido.get())).isEqualTo(i.at("/peticion/ejemplo"));
        }
    }

    @Test
    @DisplayName("limite: mas de 20 van en varios pedidos sin perder ninguno, y al primero que coincide se para")
    void deAVeinte() throws Exception {
        for (var caso : List.of(List.of(20, 1), List.of(21, 2), List.of(45, 3))) {
            try (var s = new ServidorHttpDePrueba(200, "{\"resultado\":\"DISTINTO\"}", 0)) {
                assertThat(cliente(s.url(), SERVICIO).comparar(PERSONA, documentos(caso.get(0))))
                        .contains(Comparacion.DISTINTO);
                assertThat(s.pedidos.get()).isEqualTo(caso.get(1));
                assertThat(JSON.readTree(s.cuerpoRecibido.get()).path("documentos"))
                        .hasSize((caso.get(0) - 1) % 20 + 1);
            }
        }
        try (var s = new ServidorHttpDePrueba(200, "{\"resultado\":\"MISMO_NUMERO\"}", 0)) {
            assertThat(cliente(s.url(), SERVICIO).comparar(PERSONA, documentos(45)))
                    .contains(Comparacion.MISMO_NUMERO);
            assertThat(s.pedidos.get()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "invalido: 503, 403, resultado desconocido, sin credencial o sin respuesta a tiempo no son un «distinto»")
    void noContesto() throws Exception {
        for (String id : List.of("sin-clave", "otra-identidad")) {
            JsonNode i = interaccion(id);
            try (var s = new ServidorHttpDePrueba(
                    i.at("/respuesta/estado").asInt(),
                    i.at("/respuesta/ejemplo").toString(),
                    0)) {
                assertThat(cliente(s.url(), SERVICIO).comparar(PERSONA, documentos(1)))
                        .as(id)
                        .isEmpty();
            }
        }
        for (String cuerpo : List.of("{\"resultado\":\"OTRO\"}", "{}", "no es json")) {
            try (var s = new ServidorHttpDePrueba(200, cuerpo, 0)) {
                assertThat(cliente(s.url(), SERVICIO).comparar(PERSONA, documentos(1)))
                        .as(cuerpo)
                        .isEmpty();
            }
        }
        try (var lento = new ServidorHttpDePrueba(200, "{\"resultado\":\"DISTINTO\"}", 2_000)) {
            assertThat(cliente(lento.url(), SERVICIO).comparar(PERSONA, documentos(1)))
                    .isEmpty();
            assertThat(cliente(lento.url(), CredencialDeServicio.fija("")).comparar(PERSONA, documentos(1)))
                    .isEmpty();
        }
    }

    @Test
    @DisplayName("el pacto dice lo mismo que el contrato real de kyc: ruta, campos, tope y resultados")
    void contraElContratoReal() throws Exception {
        JsonNode kyc = JSON.valueToTree(new Yaml()
                .<Object>load(Files.readString(desdeLaRaiz("servicios/kyc/src/main/resources/openapi/kyc.yaml"))));
        JsonNode esquemas = kyc.at("/components/schemas");
        assertThat(kyc.path("paths")
                        .path(interaccion("igual").at("/peticion/ruta").asText())
                        .has("post"))
                .isTrue();
        List<String> obligatorios = new ArrayList<>();
        esquemas.at("/ComparacionDeDocumento/required").forEach(c -> obligatorios.add(c.asText()));
        List<String> enviados = new ArrayList<>();
        interaccion("igual").at("/peticion/ejemplo").fieldNames().forEachRemaining(enviados::add);
        assertThat(enviados).containsExactlyInAnyOrderElementsOf(obligatorios);
        assertThat(esquemas.at("/ComparacionDeDocumento/properties/documentos/maxItems")
                        .asInt())
                .isEqualTo(20);
        List<String> resultados = new ArrayList<>();
        esquemas.at("/ResultadoDeComparacion/properties/resultado/enum").forEach(r -> resultados.add(r.asText()));
        assertThat(resultados)
                .containsExactlyInAnyOrderElementsOf(IntStream.range(0, Comparacion.values().length)
                        .mapToObj(n -> Comparacion.values()[n].name())
                        .toList());
    }
}
