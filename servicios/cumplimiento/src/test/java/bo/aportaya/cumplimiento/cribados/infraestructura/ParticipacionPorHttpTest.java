package bo.aportaya.cumplimiento.cribados.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.dominio.ParticipacionEnExpediente.Respuesta;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** E7 · {@code consultarParticipacionEnExpediente} de publicidad contra un servidor HTTP de verdad, en tres niveles. */
class ParticipacionPorHttpTest {

    private static final UUID SOCIO = UUID.fromString("eeeeeeee-0000-4000-8000-000000000051");
    private static final UUID QUIEN = UUID.fromString("eeeeeeee-0000-4000-8000-000000000052");
    private final AtomicReference<String> autorizacion = new AtomicReference<>();

    private Respuesta contra(int estado, String cuerpo, CredencialDeServicio credencial) throws IOException {
        HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        s.createContext("/socios/interno/" + SOCIO + "/participacion/" + QUIEN, x -> {
            autorizacion.set(x.getRequestHeaders().getFirst("Authorization"));
            byte[] b = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(estado, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        s.start();
        try {
            return adaptador("http://127.0.0.1:" + s.getAddress().getPort(), credencial)
                    .de(SOCIO, QUIEN);
        } finally {
            s.stop(0);
        }
    }

    private static ParticipacionPorHttp adaptador(String url, CredencialDeServicio credencial) {
        return new ParticipacionPorHttp(RestClient.builder(), url, ConfiguracionDeCircuito.porOmision(), credencial);
    }

    private static String json(UUID socio, UUID quien, String intervino) {
        return "{\"socioId\":\"" + socio + "\",\"usuarioId\":\"" + quien + "\",\"intervino\":" + intervino + "}";
    }

    @Test
    @DisplayName("correcto: lee si intervino, con la identidad del servicio")
    void correcto() throws Exception {
        var servicio = CredencialDeServicio.fija("token-de-servicio");
        assertThat(contra(200, json(SOCIO, QUIEN, "true"), servicio)).isEqualTo(Respuesta.INTERVINO);
        assertThat(contra(200, json(SOCIO, QUIEN, "false"), servicio)).isEqualTo(Respuesta.NO_INTERVINO);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio");
    }

    @Test
    @DisplayName(
            "límite e inválido: respuesta de otro, sin booleano, 404, 500 o servicio apagado → no se sabe, nunca «no intervino»")
    void sinSaber() throws Exception {
        var servicio = CredencialDeServicio.fija("token-de-servicio");
        assertThat(contra(200, json(SOCIO, SOCIO, "false"), servicio)).isEqualTo(Respuesta.SIN_SABER);
        assertThat(contra(200, json(SOCIO, QUIEN, "null"), servicio)).isEqualTo(Respuesta.SIN_SABER);
        assertThat(contra(200, json(SOCIO, QUIEN, "\"false\""), servicio)).isEqualTo(Respuesta.SIN_SABER);
        assertThat(contra(404, "{}", servicio)).isEqualTo(Respuesta.SIN_SABER);
        assertThat(contra(500, "{}", servicio)).isEqualTo(Respuesta.SIN_SABER);
        assertThat(adaptador("http://127.0.0.1:1", servicio).de(SOCIO, QUIEN)).isEqualTo(Respuesta.SIN_SABER);
    }
}
