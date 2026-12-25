package bo.aportaya.publicidad;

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
 * Encender publicidad por primera vez no pierde lo publicado mientras estuvo apagado. El evento se publica en el
 * {@code @BeforeAll}, antes de que exista el contexto, y el grupo de consumo es nuevo ({@code spring.application.name}
 * propio): con el {@code latest} que Kafka trae por omision, no lo leeria nunca. {@code auto-offset-reset} NO se fuerza:
 * vale el de {@code application.yml}. El proceso, el broker, la base y el rol {@code svc_publicidad} son los reales.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=publicidad-encendido")
@DirtiesContext
class ArranqueConEventosPreviosTest {

    private static UUID cribado;
    private static UUID liberacion;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_publicidad");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("PUBLICIDAD_SERVICIO_CLAVE", () -> "");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
        registro.add("PUBLICIDAD_ENTREGA_PEPPER", () -> "sintetico-de-prueba-0123456789abcdef");
    }

    @BeforeAll
    static void publicarConElServicioApagado() {
        cribado = EventoPrevio.publicar(
                "aportaya.cumplimiento.cribado_resuelto",
                "{\"cribadoId\":\"%s\",\"referenciaId\":\"%s\",\"resultado\":\"DESCARTADA\"}"
                        .formatted(UUID.randomUUID(), UUID.randomUUID()));
        liberacion = EventoPrevio.publicar(
                "aportaya.nucleo_financiero.retencion_liberada",
                "{\"referenciaTipo\":\"COMPRA_A_ALIADO\",\"referenciaId\":\"%s\",\"retencionId\":\"%s\"}"
                        .formatted(UUID.randomUUID(), UUID.randomUUID()));
    }

    @Test
    @DisplayName("el cribado resuelto y la retencion liberada con publicidad apagado se consumen al encenderlo")
    void consumeLoAnterior() {
        EventoPrevio.esperarConsumo("publicidad", cribado);
        EventoPrevio.esperarConsumo("publicidad", liberacion);

        // Ninguno era de un socio ni de una compra de esta base: consumirlos no crea nada.
        assertThat(EventoPrevio.contar(
                        "SELECT count(*) FROM publicidad.evento_consumido WHERE id_evento IN (?, ?)",
                        cribado,
                        liberacion))
                .isEqualTo(2);
    }
}
