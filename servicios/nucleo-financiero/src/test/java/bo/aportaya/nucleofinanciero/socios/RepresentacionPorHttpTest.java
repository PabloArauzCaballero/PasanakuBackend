package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.aplicacion.AccesoDeSocio;
import bo.aportaya.nucleofinanciero.socios.aplicacion.ErrorDeSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoRepresenta;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios.Representa;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.nucleofinanciero.socios.infraestructura.RepresentacionPorHttp;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

/**
 * H2.S5.M3 (CU-148): el cliente de {@code publicidad.consultarRepresentacion} contra un servidor HTTP LOCAL que hace de
 * DOBLE del contrato publicidad 1.4.0 (regla 65: L1 todavia no la implementa en TEST). Tres niveles: correcto (ADMIN),
 * limite (404 sin vinculo; socio SUSPENDIDO), invalido (500, lento, cuerpo de otro socio, sin credencial). Todo lo
 * invalido termina en 503 AP-CU148-02 a traves de {@link AccesoDeSocio}: nunca autoriza ni se vuelve 500.
 */
class RepresentacionPorHttpTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");
    private static final UUID PERSONA = UUID.fromString("00000000-0000-4000-8000-0000000000bb");

    private HttpServer servidor;
    private final AtomicReference<Respuesta> respuesta = new AtomicReference<>();
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicInteger pedidos = new AtomicInteger();

    record Respuesta(int estado, String cuerpo, long demoraMs) {}

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/socios/interno/", intercambio -> {
            pedidos.incrementAndGet();
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            Respuesta r = respuesta.get();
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
        // Un hilo por pedido: sin esto el pedido lento deja en cola a los siguientes, que vencen por timeout y pasan
        // por
        // la razon equivocada (asi sobrevivia el mutante M6 de R0 #636).
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private RepresentacionPorHttp cliente(CredencialDeServicio credencial) {
        return new RepresentacionPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                Duration.ofMillis(400),
                credencial);
    }

    private RepresentacionPorHttp cliente() {
        return cliente(CredencialDeServicio.fija("token-de-servicio-sintetico"));
    }

    private static String cuerpo(UUID socio, UUID persona, String rol, String estado) {
        return "{\"socioId\":\"%s\",\"usuarioId\":\"%s\",\"rol\":\"%s\",\"estadoSocio\":\"%s\"}"
                .formatted(socio, persona, rol, estado);
    }

    /** Lo que hace la aplicacion con el veredicto: el rechazo con su estado, o el rol. */
    private Object acceso(RepresentacionPorHttp cliente) {
        var ctx = ContextoSesion.de(
                PERSONA, "ANUNCIANTE", new Traza(UUID.randomUUID().toString()));
        try {
            return new AccesoDeSocio(cliente)
                    .exigir(SOCIO, ctx, Set.of(RolDelSocio.ADMIN, RolDelSocio.VENTAS), CodigoError.de(148, 1));
        } catch (ErrorDeSocio e) {
            return e.estado() + " " + e.codigo().valor();
        }
    }

    @Test
    @DisplayName("correcto: ADMIN del socio con el token de servicio en Authorization")
    void correcto() {
        respuesta.set(new Respuesta(200, cuerpo(SOCIO, PERSONA, "ADMIN", "ACTIVO"), 0));

        var veredicto = cliente().consultar(SOCIO, PERSONA);

        assertThat(veredicto).isEqualTo(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio-sintetico");
        assertThat(acceso(cliente())).isEqualTo(RolDelSocio.ADMIN);
    }

    @Test
    @DisplayName("invalido: un 404 que no es la respuesta de publicidad no dice que sea ajeno: no se sabe")
    void otro404() {
        for (String cuerpo : new String[] {
            "", "{}", "<html>Not Found</html>", "{\"status\":404,\"error\":\"Not Found\",\"path\":\"/socios\"}"
        }) {
            respuesta.set(new Respuesta(404, cuerpo, 0));
            assertThatThrownBy(() -> cliente().consultar(SOCIO, PERSONA))
                    .as(cuerpo)
                    .isInstanceOf(org.springframework.web.client.RestClientResponseException.class);
        }
    }

    @Test
    @DisplayName(
            "limite: 404 es NoRepresenta (404 al cliente); ATENCION es 403 AP-CU148-01; SUSPENDIDO conserva el rol")
    void limite() {
        respuesta.set(
                new Respuesta(404, "{\"codigo\":\"AP-VAL-05\",\"mensaje\":\"No encontramos lo que buscas.\"}", 0));
        assertThat(cliente().consultar(SOCIO, PERSONA)).isInstanceOf(NoRepresenta.class);
        assertThat(acceso(cliente())).isEqualTo(HttpStatus.NOT_FOUND + " AP-CU148-03");

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, PERSONA, "ATENCION", "ACTIVO"), 0));
        assertThat(acceso(cliente())).isEqualTo(HttpStatus.FORBIDDEN + " AP-CU148-01");

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, PERSONA, "VENTAS", "SUSPENDIDO"), 0));
        assertThat(cliente().consultar(SOCIO, PERSONA)).isEqualTo(new Representa(RolDelSocio.VENTAS, "SUSPENDIDO"));
    }

    @Test
    @DisplayName(
            "invalido: 500, lento, otro socio, otra persona, rol desconocido y sin credencial terminan en 503 AP-CU148-02")
    void invalido() {
        String noVerificable = HttpStatus.SERVICE_UNAVAILABLE + " AP-CU148-02";

        respuesta.set(new Respuesta(500, "{}", 0));
        assertThatThrownBy(() -> cliente().consultar(SOCIO, PERSONA)).isInstanceOf(RuntimeException.class);
        assertThat(acceso(cliente())).isEqualTo(noVerificable);

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, PERSONA, "ADMIN", "ACTIVO"), 1_500));
        assertThat(acceso(cliente())).isEqualTo(noVerificable);

        respuesta.set(new Respuesta(200, cuerpo(UUID.randomUUID(), PERSONA, "ADMIN", "ACTIVO"), 0));
        assertThat(acceso(cliente())).isEqualTo(noVerificable);

        // H10 · M6: la representacion de OTRA persona en el MISMO socio no autoriza a quien pide (BOLA).
        respuesta.set(new Respuesta(200, cuerpo(SOCIO, UUID.randomUUID(), "ADMIN", "ACTIVO"), 0));
        assertThat(acceso(cliente())).isEqualTo(noVerificable);

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, PERSONA, "DUENO", "ACTIVO"), 0));
        assertThat(acceso(cliente())).isEqualTo(noVerificable);

        respuesta.set(new Respuesta(200, "no es json", 0));
        assertThat(acceso(cliente())).isEqualTo(noVerificable);

        int antes = pedidos.get();
        assertThat(cliente(CredencialDeServicio.ninguna()).consultar(SOCIO, PERSONA))
                .isInstanceOf(NoVerificable.class);
        assertThat(pedidos.get()).as("sin credencial no sale ninguna peticion").isEqualTo(antes);
    }

    @Test
    @DisplayName("caida REAL: publicidad apagada (puerto cerrado, conexion rechazada) → 503 AP-CU148-02 sin numeros")
    void caidaReal() throws Exception {
        int cerrado;
        try (var zocalo = new java.net.ServerSocket(0)) {
            cerrado = zocalo.getLocalPort();
        }
        var apagada = new RepresentacionPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + cerrado,
                Duration.ofMillis(400),
                CredencialDeServicio.fija("token-de-servicio-sintetico"));

        assertThatThrownBy(() -> apagada.consultar(SOCIO, PERSONA)).isInstanceOf(RuntimeException.class);
        assertThat(acceso(apagada)).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE + " AP-CU148-02");
        System.out.println("CAIDA | publicidad apagada de verdad (127.0.0.1:" + cerrado + " cerrado) -> "
                + acceso(apagada) + " | la billetera no lee ningun numero antes de este control");
    }
}
