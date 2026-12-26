package bo.aportaya.aportes.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestClient;

/** El cliente real contra un servidor HTTP local con la forma de {@code listarMisParticipaciones} (doble declarado, regla 65). */
class ParticipacionesDeLaSesionPorHttpTest {

    private static final UUID UNA = UUID.fromString("a2280000-0000-4000-8000-000000000001");
    private static final UUID OTRA = UUID.fromString("a2280000-0000-4000-8000-000000000002");

    private HttpServer grupos;
    private volatile String cuerpo;
    private volatile int estado = 200;
    private ParticipacionesDeLaSesionPorHttp participaciones;

    @BeforeEach
    void levantar() throws IOException {
        grupos = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        grupos.createContext("/grupos/participaciones", x -> {
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, bytes.length);
            x.getResponseBody().write(bytes);
            x.close();
        });
        grupos.start();
        participaciones = new ParticipacionesDeLaSesionPorHttp(
                clienteEstricto(),
                "http://127.0.0.1:" + grupos.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision());
    }

    /** El JSON de produccion rechaza un campo que no conoce; el de {@code RestClient.builder()} a secas lo tapa. */
    private static RestClient.Builder clienteEstricto() {
        var json =
                new ObjectMapper().findAndRegisterModules().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        return RestClient.builder().messageConverters(c -> {
            c.clear();
            c.add(new MappingJackson2HttpMessageConverter(json));
        });
    }

    @AfterEach
    void bajar() {
        grupos.stop(0);
    }

    @Test
    @DisplayName("correcto y limite · todas las suyas; en ningun grupo es una lista vacia, que es saberlo")
    void lasSuyas() {
        cuerpo = "[{\"participanteId\":\"%s\",\"grupoId\":\"%s\",\"campoNuevo\":1},{\"participanteId\":\"%s\"}]"
                .formatted(UNA, UUID.randomUUID(), OTRA);
        assertThat(participaciones.consultar())
                .hasValueSatisfying(p -> assertThat(p).containsExactly(UNA, OTRA));

        cuerpo = "[]";
        assertThat(participaciones.consultar())
                .hasValueSatisfying(p -> assertThat(p).isEmpty());
    }

    @Test
    @DisplayName(
            "invalido · rechazo, caida, cuerpo ilegible, una sin identificador o apagado: no se sabe, y no es una lista vacia")
    void noSeSabe() {
        for (String malo : new String[] {
            "esto no es json", "[{}]", "[null]", "[{\"participanteId\":\"" + UNA + "\"},{\"participanteId\":null}]"
        }) {
            cuerpo = malo;
            assertThat(participaciones.consultar()).as(malo).isEmpty();
        }
        cuerpo = "[]";
        for (int codigo : new int[] {403, 404, 500, 503}) {
            estado = codigo;
            assertThat(participaciones.consultar()).as("" + codigo).isEmpty();
        }
        grupos.stop(0);
        assertThat(participaciones.consultar()).as("apagado").isEmpty();
    }
}
