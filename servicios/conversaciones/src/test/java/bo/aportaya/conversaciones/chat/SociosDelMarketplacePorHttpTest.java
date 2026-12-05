package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.dominio.puertos.DependenciaNoDisponible;
import bo.aportaya.conversaciones.infraestructura.clientes.ConfiguracionDeClientes;
import bo.aportaya.conversaciones.infraestructura.clientes.SociosDelMarketplacePorHttp;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * El adaptador REAL hacia publicidad 1.3.0 contra un servidor HTTP local que hace de publicidad (regla 65: doble del
 * otro lado del cable, no del adaptador). Correcto, limite e invalido, mas el circuito abierto (regla 98.2).
 */
class SociosDelMarketplacePorHttpTest {

    private HttpServer servidor;
    private final AtomicReference<Respuesta> respuesta = new AtomicReference<>();
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private SociosDelMarketplacePorHttp socios;

    record Respuesta(int estado, String cuerpo, long demoraMs) {}

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/publicidad", intercambio -> {
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            var r = respuesta.get();
            try {
                Thread.sleep(r.demoraMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] cuerpo = r.cuerpo().getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(r.estado(), cuerpo.length == 0 ? -1 : cuerpo.length);
            if (cuerpo.length > 0) {
                intercambio.getResponseBody().write(cuerpo);
            }
            intercambio.close();
        });
        servidor.start();
        socios = adaptador(Optional.of("token-sintetico"));
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private SociosDelMarketplacePorHttp adaptador(Optional<String> token) {
        return new SociosDelMarketplacePorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                Duration.ofMillis(300),
                ConfiguracionDeClientes.circuito(4, 50, Duration.ofSeconds(30)),
                () -> token);
    }

    @Test
    @DisplayName("correcto: el socio ACTIVO llega con nombre y logo, y viaja el token de la persona")
    void socioActivo() {
        UUID socio = UUID.randomUUID();
        respuesta.set(new Respuesta(200, perfil(socio, "\"https://cdn.ejemplo.invalid/l.png\""), 0));

        var visto = socios.socioActivo(socio).orElseThrow();

        assertThat(visto.nombrePublico()).isEqualTo("Socio Sintetico");
        assertThat(visto.logoUrl()).isEqualTo("https://cdn.ejemplo.invalid/l.png");
        assertThat(autorizacion.get()).isEqualTo("Bearer token-sintetico");
    }

    @Test
    @DisplayName("limite: logo nulo y producto de otro socio")
    void limites() {
        UUID socio = UUID.randomUUID();
        respuesta.set(new Respuesta(200, perfil(socio, "null"), 0));
        assertThat(socios.socioActivo(socio).orElseThrow().logoUrl()).isNull();

        respuesta.set(new Respuesta(200, publicacion(UUID.randomUUID()), 0));
        assertThat(socios.publicacionDelSocio(UUID.randomUUID(), socio)).isFalse();
        respuesta.set(new Respuesta(200, publicacion(socio), 0));
        assertThat(socios.publicacionDelSocio(UUID.randomUUID(), socio)).isTrue();
    }

    @Test
    @DisplayName("limite: publicidad lenta (mas que el timeout) falla cerrado")
    void lenta() {
        respuesta.set(new Respuesta(200, perfil(UUID.randomUUID(), "null"), 1000));
        assertThatThrownBy(() -> socios.socioActivo(UUID.randomUUID())).isInstanceOf(DependenciaNoDisponible.class);
    }

    @Test
    @DisplayName("invalido: 404 es «no existe»; 500, cuerpo ilegible, sin token o caida fallan cerrado")
    void invalidos() {
        respuesta.set(new Respuesta(404, "", 0));
        assertThat(socios.socioActivo(UUID.randomUUID())).isEmpty();
        assertThat(socios.publicacionDelSocio(UUID.randomUUID(), UUID.randomUUID()))
                .isFalse();

        respuesta.set(new Respuesta(500, "{}", 0));
        assertThatThrownBy(() -> socios.socioActivo(UUID.randomUUID())).isInstanceOf(DependenciaNoDisponible.class);

        respuesta.set(new Respuesta(200, "<html>no es json", 0));
        assertThatThrownBy(() -> socios.socioActivo(UUID.randomUUID())).isInstanceOf(DependenciaNoDisponible.class);

        respuesta.set(new Respuesta(200, perfil(UUID.randomUUID(), "null"), 0));
        assertThatThrownBy(() -> socios.socioActivo(UUID.randomUUID()))
                .as("un perfil de OTRO socio esta fuera de contrato")
                .isInstanceOf(DependenciaNoDisponible.class);

        assertThatThrownBy(() -> adaptador(Optional.empty()).socioActivo(UUID.randomUUID()))
                .isInstanceOf(DependenciaNoDisponible.class);

        servidor.stop(0);
        assertThatThrownBy(() -> socios.socioActivo(UUID.randomUUID())).isInstanceOf(DependenciaNoDisponible.class);
    }

    @Test
    @DisplayName("invalido: con el circuito abierto la llamada ni sale; un 404 no lo abre")
    void circuito() {
        var fresco = adaptador(Optional.of("token-sintetico"));
        respuesta.set(new Respuesta(404, "", 0));
        for (int i = 0; i < 6; i++) {
            assertThat(fresco.socioActivo(UUID.randomUUID())).isEmpty();
        }
        respuesta.set(new Respuesta(503, "{}", 0));
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> fresco.socioActivo(UUID.randomUUID())).isInstanceOf(DependenciaNoDisponible.class);
        }
        autorizacion.set(null);
        respuesta.set(new Respuesta(200, perfil(UUID.randomUUID(), "null"), 0));
        assertThatThrownBy(() -> fresco.socioActivo(UUID.randomUUID())).isInstanceOf(DependenciaNoDisponible.class);
        assertThat(autorizacion.get()).as("abierto: no salio ninguna llamada").isNull();
    }

    private static String perfil(UUID socio, String logo) {
        return "{\"socioId\":\"" + socio + "\",\"nombre\":\"Socio Sintetico\",\"logoUrl\":" + logo
                + ",\"calificacion\":{},\"ventasConfirmadas\":0,\"publicacionesActivas\":0}";
    }

    private static String publicacion(UUID socio) {
        return "{\"publicacionId\":\"" + UUID.randomUUID() + "\",\"aliado\":{\"socioId\":\"" + socio
                + "\",\"nombre\":\"Socio Sintetico\"},\"titulo\":\"Producto\"}";
    }
}
