package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.dominio.VinculosDelNegocio.Vinculo;
import bo.aportaya.nucleofinanciero.socios.infraestructura.VinculosPorHttp;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Condicion 188 · el cliente de {@code publicidad.consultarVinculo}, contra un doble declarado del contrato (regla 65). */
class VinculosPorHttpTest {

    private static final UUID SOCIO = UUID.randomUUID();
    private static final UUID PERSONA = UUID.randomUUID();

    private HttpServer publicidad;
    private volatile int estado = 200;
    private volatile int demora;
    private volatile String cuerpo = "";
    private volatile String pedido;

    @BeforeEach
    void levantar() throws Exception {
        publicidad = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        publicidad.createContext("/", i -> {
            pedido = i.getRequestURI() + " " + i.getRequestHeaders().getFirst("Authorization");
            try {
                Thread.sleep(demora);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] datos = cuerpo.getBytes(StandardCharsets.UTF_8);
            i.getResponseHeaders().add("Content-Type", "application/json");
            i.sendResponseHeaders(estado, datos.length);
            i.getResponseBody().write(datos);
            i.close();
        });
        publicidad.setExecutor(Executors.newCachedThreadPool());
        publicidad.start();
    }

    @AfterEach
    void bajar() {
        publicidad.stop(0);
    }

    private VinculosPorHttp cliente(Optional<String> token) {
        return new VinculosPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + publicidad.getAddress().getPort(),
                Duration.ofMillis(400),
                () -> token);
    }

    private Vinculo preguntar() {
        return cliente(Optional.of("token-sintetico")).entre(SOCIO, PERSONA);
    }

    private void contesta(UUID socio, UUID persona, String vinculado) {
        cuerpo = "{\"socioId\":\"%s\",\"usuarioId\":\"%s\"%s}".formatted(socio, persona, vinculado);
    }

    @Test
    @DisplayName("correcto · pregunta por doce meses, con la credencial del servicio, y lee si hay vinculo")
    void lee() {
        contesta(SOCIO, PERSONA, ",\"vinculado\":true");
        assertThat(preguntar()).isEqualTo(Vinculo.PARTE);
        assertThat(pedido)
                .isEqualTo("/socios/interno/%s/vinculos/%s?meses=12 Bearer token-sintetico".formatted(SOCIO, PERSONA));
        contesta(SOCIO, PERSONA, ",\"vinculado\":false");
        assertThat(preguntar()).isEqualTo(Vinculo.AJENA);
    }

    @Test
    @DisplayName("limite · si falta la declaracion no es «ajena» ni «parte»: tiene su propio estado")
    void faltaDeclaracion() {
        contesta(SOCIO, PERSONA, ",\"vinculado\":true,\"faltaDeclaracion\":true");
        assertThat(preguntar()).isEqualTo(Vinculo.FALTA_DECLARACION);
        contesta(SOCIO, PERSONA, ",\"vinculado\":false,\"faltaDeclaracion\":null");
        assertThat(preguntar()).isEqualTo(Vinculo.AJENA);
    }

    @Test
    @DisplayName("invalido · otra persona, otro negocio, sin decir si hay vinculo, 404, 500 o lento: nunca «ajena»")
    void noSeSabe() {
        contesta(SOCIO, UUID.randomUUID(), ",\"vinculado\":false");
        assertThatThrownBy(this::preguntar).isInstanceOf(IllegalStateException.class);
        contesta(UUID.randomUUID(), PERSONA, ",\"vinculado\":false");
        assertThatThrownBy(this::preguntar).isInstanceOf(IllegalStateException.class);
        contesta(SOCIO, PERSONA, "");
        assertThatThrownBy(this::preguntar).isInstanceOf(IllegalStateException.class);
        contesta(SOCIO, PERSONA, ",\"vinculado\":false");
        for (int falla : new int[] {404, 403, 500}) {
            estado = falla;
            assertThatThrownBy(this::preguntar).as("" + falla).isInstanceOf(RuntimeException.class);
        }
        estado = 200;
        demora = 1_500;
        assertThatThrownBy(this::preguntar).isInstanceOf(RuntimeException.class);
        assertThat(cliente(Optional.empty()).entre(SOCIO, PERSONA)).isEqualTo(Vinculo.NO_SE_SABE);
    }
}
