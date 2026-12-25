package bo.aportaya.entregas;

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
 * Encender entregas por primera vez no pierde lo publicado mientras estuvo apagado. El evento se publica en el
 * {@code @BeforeAll}, antes de que exista el contexto, y el grupo de consumo es nuevo ({@code spring.application.name}
 * propio): con el {@code latest} que Kafka trae por omision, no lo leeria nunca. {@code auto-offset-reset} NO se fuerza:
 * vale el de {@code application.yml}. El proceso, el broker, la base y el rol {@code svc_entregas} son los reales.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=entregas-encendido")
@DirtiesContext
class ArranqueConEventosPreviosTest {

    private static final UUID TURNO = UUID.randomUUID();
    private static UUID evento;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_entregas");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("ENTREGAS_STEP_UP_EXIGIDO_DESDE", () -> "2026-12-15T00:00:00Z");
        registro.add("ENTREGAS_LLAVE_CIFRADO_CUENTAS", () -> "llave-de-cifrado-de-prueba");
        registro.add("ENTREGAS_ENTREGA_AUTOMATICA_HABILITADA", () -> "true");
        registro.add("ENTREGAS_METODO_DESEMBOLSO", () -> "ACH_INTERBANCARIA");
        registro.add("ENTREGAS_PROVEEDOR_DESEMBOLSO_ID", () -> "a0c00000-0000-4000-8000-000000000001");
    }

    @BeforeAll
    static void publicarConElServicioApagado() {
        evento = EventoPrevio.publicar(
                "aportaya.grupos.turnos_asignados",
                """
                {"grupoId":"%s","turnos":[{"turnoId":"%s","numero":1,"periodoId":"%s","cupoId":"%s",
                 "titularParticipanteId":"%s","version":1,"titularUsuarioId":"%s"}]}
                """
                        .formatted(
                                UUID.randomUUID(),
                                TURNO,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                UUID.randomUUID()));
    }

    @Test
    @DisplayName("los turnos asignados con entregas apagado se conocen al encenderlo: sin ellos no hay a quien pagar")
    void consumeLoAnterior() {
        EventoPrevio.esperarConsumo("entregas", evento);

        assertThat(EventoPrevio.contar("SELECT count(*) FROM entregas.turno_del_grupo WHERE turno_id = ?", TURNO))
                .isEqualTo(1);
    }
}
