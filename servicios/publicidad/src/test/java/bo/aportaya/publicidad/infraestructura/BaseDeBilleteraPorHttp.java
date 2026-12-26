package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Apartado;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** El otro lado de {@link BilleteraPorHttp}: un HTTP de verdad en el loopback que guarda lo que recibio (doble declarado). */
abstract class BaseDeBilleteraPorHttp {

    static final UUID RETENCION = UUID.fromString("b9000000-0000-4000-8000-0000000000a1");
    static final UUID TRANSACCION = UUID.fromString("b9000000-0000-4000-8000-0000000000a2");
    static final CredencialDeServicio SERVICIO = CredencialDeServicio.fija("token-de-servicio-publicidad");
    static final OffsetDateTime VENCE = OffsetDateTime.of(2026, 12, 11, 12, 0, 0, 0, ZoneOffset.UTC);

    static final io.micrometer.core.instrument.simple.SimpleMeterRegistry METRICAS =
            new io.micrometer.core.instrument.simple.SimpleMeterRegistry();

    HttpServer servidor;
    final AtomicReference<String> autorizacion = new AtomicReference<>();
    final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    final AtomicReference<String> clave = new AtomicReference<>();
    final AtomicReference<String> ruta = new AtomicReference<>();

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
            servidor = null;
        }
    }

    BilleteraPorHttp contra(int estado, String cuerpo, CredencialDeServicio credencial) throws IOException {
        apagar();
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/billetera/", intercambio -> {
            ruta.set(intercambio.getRequestURI().getPath());
            cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            autorizacion.set(intercambio.getRequestHeaders().getFirst("Authorization"));
            clave.set(intercambio.getRequestHeaders().getFirst("Idempotency-Key"));
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                intercambio.getResponseBody().write(bytes);
            }
            intercambio.close();
        });
        servidor.start();
        return adaptador("http://127.0.0.1:" + servidor.getAddress().getPort(), credencial);
    }

    static BilleteraPorHttp adaptador(String url, CredencialDeServicio credencial) {
        var fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(500);
        fabrica.setReadTimeout(400);
        return new BilleteraPorHttp(
                RestClient.builder().requestFactory(fabrica),
                url,
                new ConfiguracionDeCircuito(10, 50, Duration.ofSeconds(30), 1),
                credencial,
                bo.aportaya.publicidad.socios.dominio.SocioDeLaCompra.ninguno(),
                METRICAS);
    }

    static String error(String codigo) {
        return "{\"codigo\":\"" + codigo + "\",\"mensaje\":\"x\",\"trazaId\":\"t\"}";
    }

    static Apartado apartado(BigDecimal monto) {
        return new Apartado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                monto,
                "BOB",
                VENCE,
                UUID.fromString("00000000-0000-4000-8000-00000000000a"),
                "clave-de-la-persona",
                java.util.Optional.of("evidencia-sintetica"));
    }
}
