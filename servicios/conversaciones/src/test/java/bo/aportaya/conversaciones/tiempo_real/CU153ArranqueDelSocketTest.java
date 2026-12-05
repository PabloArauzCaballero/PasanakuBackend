package bo.aportaya.conversaciones.tiempo_real;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.Aplicacion;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * CU-153 · el socket con el contexto ENTERO de conversaciones (guardia por omision, rutas REST de L1, cadena de
 * seguridad global): el handshake llega al manejador y no a {@code GET /conversaciones/{conversacionId}}. Lo encontro
 * el humo contra Kong 3.9.1 (H3.S2.M6): con el orden por omision el upgrade terminaba en 401. Sin los puertos de L1 en
 * el contexto, un boleto invalido igual cierra 4401 (el boleto se valida antes de exigirlos).
 */
@SpringBootTest(classes = Aplicacion.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CU153ArranqueDelSocketTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("aportaya.conversaciones.tiempo-real.fan-out.habilitado", () -> "false");
    }

    @LocalServerPort
    private int puerto;

    @Test
    @DisplayName(
            "Rechaza: un boleto invalido con el contexto entero — sin JWT el upgrade llega al socket (101) y se cierra 4401")
    void elUpgradeLlegaAlSocket() throws Exception {
        try (var c = ClienteDeSocket.conectar(puerto, "aportaya.chat.v1")) {
            assertThat(c.protocoloAceptado()).isEqualTo("aportaya.chat.v1");
            c.mandar(Map.of("tipo", "autenticar", "boleto", "A".repeat(43)));
            assertThat(c.codigoDeCierre(Duration.ofSeconds(10))).isEqualTo(4401);
        }
    }
}
