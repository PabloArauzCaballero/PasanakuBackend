package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.Identificado;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.NoExiste;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio.NoVerificable;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.infraestructura.DatosDelSocioPorHttp;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Hallazgo H7 de la revision R0 de #636 (regla 65): el cliente de la razon social y el NIT del socio contra un servidor
 * HTTP LOCAL que hace de DOBLE de publicidad 1.4.0 ({@code verExpedienteDeSocio} y {@code verPerfilDelPortal}), en tres
 * niveles. Lo invalido se PROPAGA (el circuito {@code datosDelSocio} lo cuenta y su fallback da {@code NoVerificable};
 * {@code CU149CuentaDelNegocioDeSocio} ademas traduce cualquier excepcion a 503, ver {@code CU149CuentaDelNegocioTest}); el
 * token vacio no sale. Razon social y NIT SINTETICOS.
 */
class DatosDelSocioPorHttpTest {

    private static final UUID SOCIO = UUID.fromString("00000000-0000-4000-8000-0000000000aa");

    private HttpServer servidor;
    private final AtomicReference<Respuesta> respuesta = new AtomicReference<>();
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> ruta = new AtomicReference<>();
    private final AtomicInteger pedidos = new AtomicInteger();

    record Respuesta(int estado, String cuerpo, long demoraMs) {}

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/socios/", intercambio -> {
            pedidos.incrementAndGet();
            ruta.set(intercambio.getRequestURI().getPath());
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            Respuesta r = respuesta.get();
            try {
                Thread.sleep(r.demoraMs());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] cuerpo = r.cuerpo().getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            intercambio.sendResponseHeaders(r.estado(), cuerpo.length == 0 ? -1 : cuerpo.length);
            if (cuerpo.length > 0) {
                intercambio.getResponseBody().write(cuerpo);
            }
            intercambio.close();
        });
        // Un hilo por pedido: el pedido lento no deja en cola al siguiente (que si no venceria por timeout).
        servidor.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private DatosDelSocioPorHttp cliente() {
        return new DatosDelSocioPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                Duration.ofMillis(400));
    }

    private static String cuerpo(UUID socio, String razonSocial, String nit) {
        String conNit = nit == null ? "" : ",\"nit\":\"" + nit + "\"";
        return "{\"socioId\":\"%s\",\"razonSocial\":\"%s\"%s,\"estado\":\"ACTIVO\"}"
                .formatted(socio, razonSocial, conNit);
    }

    @Test
    @DisplayName("correcto: el ADMIN pide el perfil del portal y el operador el expediente, con el token de quien pide")
    void correcto() {
        respuesta.set(new Respuesta(200, cuerpo(SOCIO, "Comercial Sintetica S.R.L.", "1020304050"), 0));

        var delPortal = cliente().consultar(SOCIO, QuienOpera.PORTAL, "token-del-admin-sintetico");
        assertThat(delPortal).isEqualTo(new Identificado("Comercial Sintetica S.R.L.", "1020304050"));
        assertThat(ruta.get()).isEqualTo("/socios/" + SOCIO + "/perfil");
        assertThat(autorizacion.get()).isEqualTo("Bearer token-del-admin-sintetico");

        var delOperador = cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-del-operador-sintetico");
        assertThat(delOperador).isEqualTo(new Identificado("Comercial Sintetica S.R.L.", "1020304050"));
        assertThat(ruta.get()).isEqualTo("/socios/expedientes/" + SOCIO);
        assertThat(autorizacion.get()).isEqualTo("Bearer token-del-operador-sintetico");
    }

    @Test
    @DisplayName("limite: 404 es NoExiste; razon social con acentos y espacios llega tal cual y coincide al normalizar")
    void limite() {
        respuesta.set(new Respuesta(404, "", 0));
        assertThat(cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-sintetico"))
                .isInstanceOf(NoExiste.class);

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, "  Panadería  Ñandú  S.R.L. ", "10 2030 4050"), 0));
        var leido = cliente().consultar(SOCIO, QuienOpera.PORTAL, "token-sintetico");
        assertThat(leido).isEqualTo(new Identificado("  Panadería  Ñandú  S.R.L. ", "10 2030 4050"));
        assertThat(((Identificado) leido).esTitular("PANADERIA ÑANDU S.R.L.", "1020304050"))
                .isTrue();
    }

    @Test
    @DisplayName("invalido: 500, lento, otro socio y sin nit se propagan al circuito; token vacio no sale")
    void invalido() {
        respuesta.set(new Respuesta(500, "{}", 0));
        assertThatThrownBy(() -> cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-sintetico"))
                .isInstanceOf(RuntimeException.class);

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, "Comercial Sintetica S.R.L.", "1020304050"), 1_500));
        assertThatThrownBy(() -> cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-sintetico"))
                .isInstanceOf(RuntimeException.class);

        respuesta.set(new Respuesta(200, cuerpo(UUID.randomUUID(), "Comercial Sintetica S.R.L.", "1020304050"), 0));
        assertThatThrownBy(() -> cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-sintetico"))
                .isInstanceOf(IllegalStateException.class);

        respuesta.set(new Respuesta(200, cuerpo(SOCIO, "Comercial Sintetica S.R.L.", null), 0));
        assertThatThrownBy(() -> cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-sintetico"))
                .isInstanceOf(IllegalStateException.class);

        respuesta.set(new Respuesta(200, "no es json", 0));
        assertThatThrownBy(() -> cliente().consultar(SOCIO, QuienOpera.OPERADOR, "token-sintetico"))
                .isInstanceOf(RuntimeException.class);

        int antes = pedidos.get();
        assertThat(cliente().consultar(SOCIO, QuienOpera.PORTAL, " ")).isInstanceOf(NoVerificable.class);
        assertThat(cliente().consultar(SOCIO, QuienOpera.PORTAL, null)).isInstanceOf(NoVerificable.class);
        assertThat(pedidos.get())
                .as("sin token de quien pide no sale ninguna peticion")
                .isEqualTo(antes);
    }
}
