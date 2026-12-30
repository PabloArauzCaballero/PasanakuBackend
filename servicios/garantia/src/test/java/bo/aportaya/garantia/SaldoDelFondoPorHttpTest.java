package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.infraestructura.SaldoDelFondoPorHttp;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** El cliente real contra un servidor HTTP del JDK: solo una respuesta completa y del grupo pedido vale. */
class SaldoDelFondoPorHttpTest {

    private static final UUID GRUPO = UUID.fromString("f3100000-0000-4000-8000-000000000001");

    private HttpServer servidor;

    @AfterEach
    void apagar() {
        if (servidor != null) {
            servidor.stop(0);
        }
    }

    private SaldoDelFondoPorHttp responde(int estado, String cuerpo, Optional<String> credencial) throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", peticion -> {
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            peticion.getResponseHeaders().add("Content-Type", "application/json");
            peticion.sendResponseHeaders(estado, bytes.length);
            peticion.getResponseBody().write(bytes);
            peticion.close();
        });
        servidor.start();
        CredencialDeServicio servicio = () -> credencial;
        return new SaldoDelFondoPorHttp(
                RestClient.builder(),
                "http://127.0.0.1:" + servidor.getAddress().getPort(),
                ConfiguracionDeCircuito.porOmision(),
                servicio);
    }

    private static String cuerpo(UUID grupo, String monto, String moneda) {
        return "{\"grupoId\":\"%s\",\"saldo\":{\"monto\":\"%s\",\"moneda\":\"%s\"}}".formatted(grupo, monto, moneda);
    }

    private Optional<Dinero> preguntar(int estado, String cuerpo) throws IOException {
        return responde(estado, cuerpo, Optional.of("t")).saldoDelFondo(GRUPO, Moneda.BOB);
    }

    @Test
    @DisplayName("correcto y limite: el importe del grupo pedido, tambien cero")
    void correcto() throws IOException {
        assertThat(preguntar(200, cuerpo(GRUPO, "250.00", "BOB"))).contains(Dinero.de("250.00", Moneda.BOB));
        apagar();
        assertThat(preguntar(200, cuerpo(GRUPO, "0.00", "BOB"))).contains(Dinero.cero(Moneda.BOB));
    }

    @Test
    @DisplayName("invalido: otro grupo, otra moneda, negativo, ilegible o error: vacio, nunca cero")
    void invalido() throws IOException {
        for (String malo : new String[] {
            cuerpo(UUID.randomUUID(), "1.00", "BOB"),
            cuerpo(GRUPO, "1.00", "USD"),
            cuerpo(GRUPO, "-1.00", "BOB"),
            cuerpo(GRUPO, "1", "BOB"),
            "{}"
        }) {
            assertThat(preguntar(200, malo)).isEmpty();
            apagar();
        }
        assertThat(preguntar(503, "{}")).isEmpty();
        apagar();
        assertThat(responde(200, cuerpo(GRUPO, "1.00", "BOB"), Optional.empty()).saldoDelFondo(GRUPO, Moneda.BOB))
                .isEmpty();
    }
}
