package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.Espera;
import bo.aportaya.plataforma.pruebas.EventoPrevio;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Encender garantia por primera vez no pierde lo publicado mientras estuvo apagado. El evento se publica en el
 * {@code @BeforeAll}, antes de que exista el contexto, y el grupo de consumo es nuevo ({@code spring.application.name}
 * propio): con el {@code latest} que Kafka trae por omision, no lo leeria nunca. {@code auto-offset-reset} NO se fuerza:
 * vale el de {@code application.yml}. El proceso, el broker, la base y el rol {@code svc_garantia} son los reales.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=garantia-encendido")
@DirtiesContext
class ArranqueConEventosPreviosTest extends BaseDeGarantia {

    private static final String APLICADO = "aportaya.nucleo_financiero.aporte_aplicado";

    private static UUID fondo;
    private static UUID recargo;
    private static UUID recargoDevuelto;

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_garantia");
        registro.add(
                "spring.kafka.bootstrap-servers", () -> BaseDePrueba.kafka().getBootstrapServers());
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("GARANTIA_SERVICIO_CLAVE", () -> "");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @BeforeAll
    static void publicarConElServicioApagado() {
        UUID grupo = fixtura.escenario(fixtura.usuario()).grupoId();
        fondo = fixtura.fondo(grupo, "200.00");
        recargo = EventoPrevio.publicar(APLICADO, aplicado(grupo, UUID.randomUUID()));
        UUID devuelta = UUID.randomUUID();
        recargoDevuelto = EventoPrevio.publicar(APLICADO, aplicado(grupo, devuelta));
        EventoPrevio.publicar(
                "aportaya.nucleo_financiero.transaccion_reversada",
                "{\"transaccionOriginalId\":\"%s\",\"transaccionReversoId\":\"%s\"}"
                        .formatted(devuelta, UUID.randomUUID()));
    }

    private static String aplicado(UUID grupo, UUID transaccion) {
        return """
                {"pagoId":"%s","obligacionId":"%s","grupoId":"%s","transaccionId":"%s","asientoId":"%s",
                 "monto":"25.00","moneda":"BOB","destino":"FONDO_GARANTIA"}
                """
                .formatted(UUID.randomUUID(), UUID.randomUUID(), grupo, transaccion, UUID.randomUUID());
    }

    @Test
    @DisplayName(
            "cuadre: dos recargos de Bs 25 y el reverso de uno, publicados con garantia apagado, dejan el fondo en 225"
                    + " al encenderlo, se lean en el orden que se lean")
    void consumeLoAnterior() {
        EventoPrevio.esperarConsumo("garantia", recargo);
        EventoPrevio.esperarConsumo("garantia", recargoDevuelto);
        Espera.hasta(
                Duration.ofSeconds(60),
                Duration.ofMillis(200),
                "el fondo no quedo en 225",
                () -> saldo().compareTo(new BigDecimal("225.00")) == 0);

        BigDecimal segunMovimientos = (BigDecimal) dslFixtura
                .fetchOne(
                        """
                        SELECT 200 + COALESCE(sum(CASE tipo WHEN 'RECARGO_MORA' THEN monto ELSE -monto END), 0)
                          FROM garantia.movimiento_fondo WHERE fondo_id = ?
                        """,
                        fondo)
                .get(0);
        assertThat(segunMovimientos).isEqualByComparingTo("225.00");
    }

    private static BigDecimal saldo() {
        return (BigDecimal) dslFixtura
                .fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", fondo)
                .get(0);
    }
}
