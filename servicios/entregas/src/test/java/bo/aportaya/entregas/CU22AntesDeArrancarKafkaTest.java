package bo.aportaya.entregas;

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

/** CU-22 · Los turnos de un grupo publicados mientras {@code entregas} no escuchaba: sin ellos nadie cobra solo. El proceso real, con Kafka y PostgreSQL (condicion 124). */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=entregas-primer-arranque")
@DirtiesContext
class CU22AntesDeArrancarKafkaTest {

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
        registro.add("ENTREGAS_STEP_UP_EXIGIDO_DESDE", () -> "2026-12-15T00:00:00Z");
        registro.add("ENTREGAS_LLAVE_CIFRADO_CUENTAS", () -> "llave-de-cifrado-de-prueba");
        registro.add("ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA", () -> "true");
        registro.add("ENTREGAS_METODO_DESEMBOLSO", () -> "ACH_INTERBANCARIA");
        registro.add("ENTREGAS_PROVEEDOR_DESEMBOLSO_ID", () -> "00000000-0000-4000-8000-000000000124");
    }

    @BeforeAll
    static void publicadoConElServicioSinArrancar() throws Exception {
        String id = AGREGADO.toString();
        evento = PublicadoAntesDeArrancar.publicar(
                "grupos.turnos_asignados",
                AGREGADO,
                """
                {"grupoId":"%s","turnos":[{"turnoId":"%s","numero":1,"periodoId":"%s","cupoId":"%s","titularParticipanteId":"%s","version":1}]}"""
                        .formatted(id, id, id, id, id));
    }

    @Test
    @DisplayName("rechaza perder lo publicado antes del primer arranque: lo procesa una sola vez")
    void loProcesaUnaVez() throws Exception {
        assertThat(PublicadoAntesDeArrancar.vecesProcesado("entregas", evento)).isEqualTo(1);
    }
}
