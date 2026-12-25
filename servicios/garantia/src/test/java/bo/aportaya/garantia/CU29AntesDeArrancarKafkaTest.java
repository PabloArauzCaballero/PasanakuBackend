package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.PublicadoAntesDeArrancar;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** CU-29 · Un grupo perfecto otorgado mientras {@code garantia} no escuchaba: sin fondo que devolver, se marca y listo. El proceso real, con Kafka y PostgreSQL (condicion 124). */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=garantia-primer-arranque")
@DirtiesContext
class CU29AntesDeArrancarKafkaTest {

    private static final UUID AGREGADO = UUID.randomUUID();
    private static UUID evento;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("GARANTIA_SERVICIO_CLAVE", () -> "");
    }

    @BeforeAll
    static void publicadoConElServicioSinArrancar() throws Exception {
        evento = PublicadoAntesDeArrancar.publicar(
                "transparencia.grupo_perfecto_otorgado",
                AGREGADO,
                "{\"grupoId\":\"" + AGREGADO + "\",\"ciclo\":\"1\"}");
    }

    @Test
    @DisplayName("rechaza perder lo publicado antes del primer arranque: lo procesa una sola vez")
    void loProcesaUnaVez() throws Exception {
        assertThat(PublicadoAntesDeArrancar.vecesProcesado("garantia", evento)).isEqualTo(1);
    }
}
