package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.seguridad.ListaDeRevocaciones;
import bo.aportaya.plataforma.web.seguridad.RevocacionDeSesion;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * F1.L4.M15 · «logout -> retiro rechazado»: el servidor REAL de nucleo-financiero (contexto completo, HTTP de verdad, token
 * verificado contra un JWKS real, PostgreSQL real) rechaza con 401 el retiro de una sesion que identidad ya cerro, y un
 * token con {@code aud} de otro servicio. Doble declarado: identidad (el token se firma aca con la forma que emite) y la
 * lista de sesiones cerradas (se registra directo en lugar de esperar el evento de Kafka, apagado en esta prueba).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CU11RetiroConSesionCerradaTest {

    private static final HttpClient HTTP =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static IdentidadesDelPacto identidades;

    @LocalServerPort
    private int puerto;

    @Autowired
    private ListaDeRevocaciones revocaciones;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) throws Exception {
        identidades = new IdentidadesDelPacto();
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.revocacion.lector.habilitado", () -> "false");
        registro.add("aportaya.jwt.jwks-uri", identidades::urlDelJwks);
        registro.add("aportaya.servicios.aportes", identidades::urlDeAportes);
        registro.add("aportaya.servicios.grupos", identidades::urlDeGrupos);
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("CUENTA_PUENTE_CUSTODIA", () -> "00000000-0000-0000-0000-0000000000c0");
        // SINTETICO (decision C, 2026-12-10): el saldo maximo real lo da Pablo y todavia no lo dio (regla 97.5.4).
        registro.add("SALDO_MAXIMO_BILLETERA_BOB", () -> "1000000.00");
        registro.add("SALDO_MAXIMO_BILLETERA_USD", () -> "150000.00");
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
    }

    @AfterAll
    static void apagar() {
        identidades.close();
    }

    private int retiroCon(String bearer) throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + puerto + "/billetera/retiros"))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .header("Authorization", "Bearer " + bearer)
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();
        return HTTP.send(pedido, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    @Test
    @DisplayName(
            "rechaza el retiro de una sesion cerrada con 401, y el de una sesion viva no se detiene en la autenticacion")
    void logoutYRetiro() throws Exception {
        UUID titular = UUID.randomUUID();
        UUID sesion = UUID.randomUUID();
        String token = identidades.delTitularConSesion(titular, sesion);

        int antes = retiroCon(token);
        assertThat(antes)
                .as("sesion viva: pasa la autenticacion (cuerpo vacio => 4xx de validacion, no 401)")
                .isNotEqualTo(401);

        Instant ahora = Instant.now();
        revocaciones.registrar(new RevocacionDeSesion(sesion, titular, ahora.minusSeconds(1), ahora.plusSeconds(900)));

        assertThat(retiroCon(token)).as("sesion cerrada: 401").isEqualTo(401);
        assertThat(retiroCon(identidades.delTitularConSesion(titular, UUID.randomUUID())))
                .as("otra sesion del mismo titular sigue sirviendo")
                .isNotEqualTo(401);
    }

    @Test
    @DisplayName("rechaza un token con aud de otro servicio o sin aud con 401 en el retiro")
    void audAjena() throws Exception {
        UUID titular = UUID.randomUUID();

        assertThat(retiroCon(identidades.conAudiencia(titular, "aportaya-entregas")))
                .as("aud de otro servicio")
                .isEqualTo(401);
        assertThat(retiroCon(identidades.conAudiencia(titular, null)))
                .as("sin aud")
                .isEqualTo(401);
        assertThat(retiroCon(identidades.conAudiencia(titular, "aportaya-nucleo-financiero")))
                .as("aud propia")
                .isNotEqualTo(401);
    }
}
