package bo.aportaya.grupos.infraestructura.clientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Lo que este servicio sabe de los otros, preguntado por sus contratos, contra un servidor HTTP real (el del JDK)
 * que hace de «el otro servicio». Doble declarado: no es identidad, organizador ni aportes; es su contrato en los
 * tres niveles. Lo que se fija es que ante la duda se deniega o se declara SIN_DATO, y nunca se supone lo bueno.
 */
class HechosPorHttpTest {
    private static final UUID USUARIO = UUID.randomUUID();
    private static final UUID GRUPO = UUID.randomUUID();

    private HttpServer servidor;
    private final Map<String, Respuesta> respuestas = new ConcurrentHashMap<>();
    private HechosPorHttp hechos;

    record Respuesta(int estado, String cuerpo, long demoraMs) {
        static Respuesta ok(String json) {
            return new Respuesta(200, json, 0);
        }

        static Respuesta estado(int codigo) {
            return new Respuesta(codigo, "{}", 0);
        }
    }

    @BeforeEach
    void levantar() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            var r = respuestas.getOrDefault(intercambio.getRequestURI().getPath(), Respuesta.estado(404));
            try {
                if (r.demoraMs() > 0) Thread.sleep(r.demoraMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] cuerpo = r.cuerpo().getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(r.estado(), cuerpo.length);
            try (var salida = intercambio.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        servidor.start();
        hechos = construir("http://127.0.0.1:" + servidor.getAddress().getPort(), Duration.ofMillis(400));
    }

    @AfterEach
    void bajar() {
        try {
            servidor.stop(0);
        } catch (RuntimeException yaBajado) {
            // el caso de «servicio caido» ya lo bajo
        }
    }

    private static HechosPorHttp construir(String url, Duration lectura) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(300));
        fabrica.setReadTimeout(lectura);
        return new HechosPorHttp(RestClient.builder().requestFactory(fabrica), url, url, url, url, url, url, url);
    }

    // --- correcto ---

    @Test
    void nivelDeKycYMorososSeLeenDeSusServicios() {
        respuestas.put("/usuarios/" + USUARIO + "/kyc", Respuesta.ok("{\"nivel\":\"INTERMEDIO\"}"));
        respuestas.put("/aportes/grupos/" + GRUPO + "/morosos", Respuesta.ok("{\"morosos\":1}"));
        assertThat(hechos.nivelDeKyc(USUARIO)).isEqualTo("INTERMEDIO");
        // F1.L1.M07: los morosos se preguntan con la identidad de servicio de grupos.
        assertThat(conCredencial().morososDelGrupo(GRUPO)).isEqualTo(1);
    }

    @Test
    void sinCredencialDeServicioLosMorososFaltanYNoSalePeticion() {
        // F1.L1.M07: sin la identidad de servicio, aportes no contestaria; el dato falta y el ingreso falla cerrado.
        respuestas.put("/aportes/grupos/" + GRUPO + "/morosos", Respuesta.ok("{\"morosos\":0}"));
        assertThat(hechos.morososDelGrupo(GRUPO))
                .isEqualTo(bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.SIN_DATO_DE_MOROSOS);
    }

    private HechosPorHttp conCredencial() {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(Duration.ofMillis(300));
        fabrica.setReadTimeout(Duration.ofMillis(400));
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        return new HechosPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                url,
                url,
                url,
                url,
                url,
                url,
                bo.aportaya.plataforma.web.clientes.CredencialDeServicio.fija("token-de-servicio-grupos"));
    }

    // --- limite ---

    @Test
    void sinRecursoEnElOtroServicioSeDeniegaOSeDeclaraSinDato() {
        // 404: nadie sabe nada de esta persona o grupo.
        assertThat(hechos.nivelDeKyc(USUARIO)).isEqualTo("NINGUNO");
        assertThat(hechos.morososDelGrupo(GRUPO)).isEqualTo(HechosDeOtrosServicios.SIN_DATO_DE_MOROSOS);
        var reputacion = hechos.reputacion(USUARIO);
        assertThat(reputacion.tieneHistorial()).isFalse();
        assertThat(hechos.restriccion(USUARIO).vigente()).isTrue();
        assertThat(hechos.restriccion(USUARIO).confirmada()).isFalse();
    }

    // --- invalido ---

    @Test
    void servicioCaidoOLentoNuncaSeInterpretaComoRespuestaBuena() {
        respuestas.put("/usuarios/" + USUARIO + "/kyc", new Respuesta(200, "{\"nivel\":\"COMPLETO\"}", 1500));
        // Timeout de lectura: la respuesta tardia no cuenta, aunque fuera afirmativa.
        assertThat(hechos.nivelDeKyc(USUARIO)).isEqualTo("NINGUNO");

        // Conexion rechazada: el servicio no esta.
        servidor.stop(0);
        assertThat(hechos.nivelDeKyc(USUARIO)).isEqualTo("NINGUNO");
        assertThat(hechos.morososDelGrupo(GRUPO)).isEqualTo(HechosDeOtrosServicios.SIN_DATO_DE_MOROSOS);
    }

    @Test
    void errorDelOtroServicioSePropagaYNoSeTomaPorPermiso() {
        respuestas.put("/usuarios/" + USUARIO + "/kyc", Respuesta.estado(503));
        assertThatThrownBy(() -> hechos.nivelDeKyc(USUARIO)).isInstanceOf(ErrorDeDominio.class);
    }

    @Test
    void cuerpoIlegibleNoSeInterpretaComoPermiso() {
        respuestas.put("/usuarios/" + USUARIO + "/kyc", Respuesta.ok("<html>proxy</html>"));
        assertThatThrownBy(() -> hechos.nivelDeKyc(USUARIO)).isInstanceOf(RuntimeException.class);
    }
}
