package bo.aportaya.cumplimiento.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.LibroNoDisponible;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * El adaptador hacia el libro contra un servidor HTTP de verdad, en los tres niveles del contrato 3.28.0. El JSON es el que
 * emite {@code OperacionesConfirmadasWebTest} del lado productor. Lo que no sea una respuesta valida es «no se pudo saber»,
 * nunca «no hay operaciones».
 */
class OperacionesDelLibroPorHttpTest {

    private static final UUID ID = UUID.fromString("eeeeeeee-0000-4000-8000-000000000141");
    private static final UUID TITULAR = UUID.fromString("eeeeeeee-0000-4000-8000-000000000142");

    private HttpServer servidor;
    private final AtomicReference<String> autorizacion = new AtomicReference<>();
    private final AtomicReference<String> consulta = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private static String fila(long secuencia, String cambios) {
        String base =
                """
                {"transaccionId":"%s","secuencia":%d,"tipo":"RECARGA","titularId":"%s",
                 "monto":{"monto":"900.00","moneda":"USD"},"ocurridaEn":"2026-12-01T03:30:00Z"}
                """
                        .formatted(ID, secuencia, TITULAR);
        if (cambios.isEmpty()) {
            return base;
        }
        String[] par = cambios.split("=>", -1);
        assertThat(base).contains(par[0]);
        return base.replace(par[0], par[1]);
    }

    private OperacionesDelLibroPorHttp contra(int estado, String cuerpo, long demoraMs, CredencialDeServicio credencial)
            throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/billetera/", intercambio -> {
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            consulta.set(URLDecoder.decode(intercambio.getRequestURI().toString(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new OperacionesDelLibroPorHttp(
                RestClient.builder().requestFactory(fabrica),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                credencial);
    }

    private OperacionesDelLibroPorHttp contra(int estado, String cuerpo) throws IOException {
        return contra(estado, cuerpo, 0, CredencialDeServicio.fija("token-de-servicio"));
    }

    @Test
    @DisplayName("CORRECTO: una operacion y una pagina, con la identidad de servicio")
    void correcto() throws IOException {
        var una = contra(200, fila(7, "")).ver(ID).orElseThrow();
        assertThat(una.titularId()).contains(TITULAR);
        assertThat(una.monto()).isEqualByComparingTo("900.00");
        assertThat(una.moneda()).isEqualTo("USD");
        assertThat(autorizacion.get()).isEqualTo("Bearer token-de-servicio");

        var pagina = contra(200, "{\"operaciones\":[" + fila(7, "") + "," + fila(9, "") + "]}")
                .despuesDe(6, 200);
        assertThat(pagina).extracting(o -> o.secuencia()).containsExactly(7L, 9L);
        assertThat(consulta.get()).endsWith("?despuesDe=6&limite=200");

        var desde = OffsetDateTime.parse("2026-11-20T00:00:00Z");
        assertThat(contra(200, "{\"operaciones\":[" + fila(7, "") + "]}").deLaPersona(TITULAR, desde))
                .hasSize(1);
        assertThat(consulta.get())
                .startsWith("/billetera/personas/" + TITULAR + "/operaciones-confirmadas?desde=2026-11-20T00:00:00Z")
                .endsWith("&despuesDe=0&limite=500");
    }

    @Test
    @DisplayName("LIMITE: sin titular, pagina vacia y 404 son respuestas validas")
    void limite() throws IOException {
        var sinTitular = contra(200, fila(7, "\"titularId\":\"" + TITULAR + "\",=>"))
                .ver(ID)
                .orElseThrow();
        assertThat(sinTitular.titularId()).isEmpty();
        assertThat(contra(200, "{\"operaciones\":[]}").despuesDe(0, 10)).isEmpty();
        assertThat(contra(404, "").ver(ID)).isEmpty();
    }

    @Test
    @DisplayName(
            "INVALIDO: 401, 403, 500, demora, sin credencial, otra operacion o un cuerpo fuera de contrato no se interpretan")
    void invalido() throws IOException {
        for (int estado : new int[] {401, 403, 422, 500}) {
            var libro = contra(estado, "{}");
            assertThatThrownBy(() -> libro.ver(ID)).isInstanceOf(LibroNoDisponible.class);
            assertThatThrownBy(() -> libro.despuesDe(0, 10)).isInstanceOf(LibroNoDisponible.class);
            assertThatThrownBy(() -> libro.deLaPersona(TITULAR, OffsetDateTime.now()))
                    .isInstanceOf(LibroNoDisponible.class);
        }
        for (String cambio : new String[] {
            "900.00=>900",
            "900.00=>-1.00",
            "\"USD\"=>\"EUR\"",
            "\"RECARGA\"=>\"\"",
            "2026-12-01T03:30:00Z=>ayer",
            ID + "=>" + TITULAR
        }) {
            var libro = contra(200, fila(7, cambio));
            assertThatThrownBy(() -> libro.ver(ID)).as(cambio).isInstanceOf(LibroNoDisponible.class);
        }
        var desordenada = contra(200, "{\"operaciones\":[" + fila(9, "") + "," + fila(7, "") + "]}");
        assertThatThrownBy(() -> desordenada.despuesDe(0, 10)).hasMessageContaining("orden");
        var sinLista = contra(200, "{}");
        assertThatThrownBy(() -> sinLista.despuesDe(0, 10)).isInstanceOf(LibroNoDisponible.class);
        var lento = contra(200, fila(7, ""), 900, CredencialDeServicio.fija("t"));
        assertThatThrownBy(() -> lento.ver(ID)).isInstanceOf(LibroNoDisponible.class);
        var sinCredencial = contra(200, fila(7, ""), 0, java.util.Optional::empty);
        assertThatThrownBy(() -> sinCredencial.ver(ID)).hasMessageContaining("credencial");
    }

    @Test
    @DisplayName("caida: con el servidor apagado falla como no disponible y el mensaje no lleva datos de la operacion")
    void apagado() throws IOException {
        var libro = contra(200, fila(7, ""));
        servidor.stop(0);
        assertThatThrownBy(() -> libro.ver(ID))
                .isInstanceOf(LibroNoDisponible.class)
                .hasMessageNotContaining("900")
                .hasMessageNotContaining(TITULAR.toString());
    }
}
