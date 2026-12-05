package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.chat.CU151IniciarConversacion;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import bo.aportaya.conversaciones.infraestructura.clientes.ConfiguracionDeClientes;
import bo.aportaya.conversaciones.infraestructura.clientes.SociosDelMarketplacePorHttp;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * Regla 98.8 · caida del dependido de punta a punta: CU-151 con el adaptador HTTP REAL hacia publicidad y PostgreSQL
 * REAL. Publicidad apagada (puerto cerrado) y publicidad lenta (mas que el timeout de 2 s de application.yml): las dos
 * responden 503 AP-CU151-03 y no queda ninguna fila (falla cerrado).
 */
class PublicidadCaidaResilienciaTest extends BaseDelChat {

    private CU151IniciarConversacion conPublicidadEn(String url) {
        var http = new SociosDelMarketplacePorHttp(
                RestClient.builder(),
                url,
                Duration.ofSeconds(2),
                ConfiguracionDeClientes.circuito(10, 50, Duration.ofSeconds(30)),
                () -> Optional.of("token-sintetico"));
        return new CU151IniciarConversacion(
                tx, acceso, http, conversaciones, participantes, mensajes, feed, eventos, vistas);
    }

    private int filasDe(UUID cliente) {
        return contar("SELECT count(*) FROM conversaciones.conversacion WHERE cliente_id = ?", cliente)
                + contar("SELECT count(*) FROM conversaciones.participante_conversacion WHERE usuario_id = ?", cliente)
                + contar(
                        "SELECT count(*) FROM conversaciones.evento_dominio WHERE payload->>'clienteId' = ?",
                        cliente.toString());
    }

    @Test
    @DisplayName("publicidad apagada: iniciarConversacion responde 503 AP-CU151-03 y no escribe ninguna fila")
    void apagada() throws IOException {
        int puerto;
        try (var libre = new ServerSocket(0)) {
            puerto = libre.getLocalPort();
        }
        UUID cliente = usuario();
        var cu = conPublicidadEn("http://127.0.0.1:" + puerto);

        assertThatThrownBy(() -> cu.iniciar(UUID.randomUUID(), null, como(cliente)))
                .isInstanceOf(ErroresDelChat.NoDisponible.class)
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU151-03"));
        assertThat(filasDe(cliente)).isZero();
    }

    @Test
    @DisplayName("publicidad lenta (2,5 s contra un timeout de 2 s): 503 AP-CU151-03 y ninguna fila")
    void lenta() throws IOException {
        var servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/publicidad", intercambio -> {
            try {
                Thread.sleep(2500);
                intercambio.sendResponseHeaders(200, -1);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                intercambio.close();
            }
        });
        servidor.start();
        try {
            UUID cliente = usuario();
            var cu = conPublicidadEn("http://127.0.0.1:" + servidor.getAddress().getPort());
            assertThatThrownBy(() -> cu.iniciar(UUID.randomUUID(), null, como(cliente)))
                    .isInstanceOf(ErroresDelChat.NoDisponible.class)
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU151-03"));
            assertThat(filasDe(cliente)).isZero();
        } finally {
            servidor.stop(0);
        }
    }
}
