package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.EventoPrevio;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Encender auditoria por primera vez no pierde lo publicado mientras estuvo apagado. El evento se publica en el
 * {@code @BeforeAll}, antes de que exista el contexto, y el grupo de consumo es nuevo ({@code spring.application.name}
 * propio): con el {@code latest} que Kafka trae por omision, no lo leeria nunca. {@code auto-offset-reset} NO se fuerza:
 * vale el de {@code application.yml}. El proceso, el broker, la base y el rol {@code svc_auditoria} son los reales.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=auditoria-encendido")
@DirtiesContext
class ArranqueConEventosPreviosTest {

    private static UUID evento;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_auditoria");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @BeforeAll
    static void publicarConElServicioApagado() {
        evento = EventoPrevio.publicar(
                "aportaya.grupos.indicador_calculado",
                """
                {"codigo":"INDICADOR_SIN_DEFINICION","nombre":"Indicador sintetico","valor":"1.00","unidad":"BOB",
                 "periodo":"2026-09","casos":1,"provisorio":false,"dimension":"GLOBAL"}
                """);
    }

    @Test
    @DisplayName("un indicador publicado con auditoria apagado se consume al encenderlo, una sola vez")
    void consumeLoAnterior() {
        EventoPrevio.esperarConsumo("auditoria", evento);

        assertThat(EventoPrevio.contar("SELECT count(*) FROM auditoria.evento_consumido WHERE id_evento = ?", evento))
                .isEqualTo(1);
    }
}
