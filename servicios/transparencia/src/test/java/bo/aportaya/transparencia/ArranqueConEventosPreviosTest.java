package bo.aportaya.transparencia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.EventoPrevio;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.EntradaBloque;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque.Hecho;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Encender transparencia por primera vez no pierde lo publicado mientras estuvo apagado. El evento se publica en el
 * {@code @BeforeAll}, antes de que exista el contexto, y el grupo de consumo es nuevo ({@code spring.application.name}
 * propio): con el {@code latest} que Kafka trae por omision, no lo leeria nunca. {@code auto-offset-reset} NO se fuerza:
 * vale el de {@code application.yml}. El proceso, el broker, la base y el rol {@code svc_transparencia} son los reales.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=transparencia-encendido")
@DirtiesContext
class ArranqueConEventosPreviosTest extends BaseDeTransparencia {

    private static UUID grupo;
    private static final UUID PERIODO = UUID.randomUUID();

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_transparencia");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("TRANSPARENCIA_SERVICIO_CLAVE", () -> "");
        registro.add("CERTIFICADOS_CLAVE_FIRMA", () -> "clave-de-prueba-no-es-un-secreto-real");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @BeforeAll
    static void publicarConElServicioApagado() {
        grupo = fixtura.grupo();
        // Un bloque ya sellado hasta hoy: el periodo viejo cae dentro, y sellarlo no necesita a los duenos de los
        // hechos.
        var hasta = OffsetDateTime.now(ZoneOffset.UTC);
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        transaccion.execute(t -> bloqueCU.sellar(
                new EntradaBloque(
                        grupo,
                        "CIERRE_PERIODO",
                        List.of(new Hecho("PAGO", UUID.randomUUID(), Map.of("monto", "500.00"), hasta.minusDays(1))),
                        hasta.minusDays(30),
                        hasta,
                        0),
                sistema));
        EventoPrevio.publicar(
                "aportaya.aportes.periodo_recaudado",
                "{\"periodoId\":\"%s\",\"grupoId\":\"%s\",\"motivo\":\"COMPLETO\",\"ocurridoEn\":\"%s\"}"
                        .formatted(PERIODO, grupo, hasta.minusDays(2)));
    }

    @Test
    @DisplayName(
            "un periodo recaudado con transparencia apagado se consume al encenderlo, y no sella otra vez lo ya sellado")
    void consumeLoAnterior() {
        // Este oyente marca por PERIODO, no por evento.
        EventoPrevio.esperarConsumo("transparencia", PERIODO);

        assertThat(EventoPrevio.contar(
                        "SELECT count(*) FROM transparencia.bloque_transparencia WHERE grupo_id = ?", grupo))
                .isEqualTo(1);
    }
}
