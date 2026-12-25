package bo.aportaya.transparencia;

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

/** CU-72 · Una disolucion cerrada mientras {@code transparencia} no escuchaba, ya cubierta por un bloque posterior. El proceso real, con Kafka y PostgreSQL (condicion 124). */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=transparencia-primer-arranque")
@DirtiesContext
class CU72AntesDeArrancarKafkaTest {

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
        registro.add("TRANSPARENCIA_SERVICIO_CLAVE", () -> "");
        registro.add("CERTIFICADOS_CLAVE_FIRMA", () -> "clave-de-prueba-no-es-un-secreto-real");
    }

    @BeforeAll
    static void publicadoConElServicioSinArrancar() throws Exception {
        UUID grupo = UUID.randomUUID();
        // Un bloque posterior ya la cubre: se procesa sin pedirle nada al mayor.
        try (var c = BaseDePrueba.conexion();
                var sinReglas = c.createStatement();
                var s = c.prepareStatement(
                        """
                        INSERT INTO transparencia.bloque_transparencia
                               (grupo_id, numero_bloque, hash_bloque_anterior, raiz_merkle, hash_bloque, cantidad_eventos,
                                periodo_cubierto_desde, periodo_cubierto_hasta, sellado_en)
                        VALUES (?, 2, repeat('0', 64), repeat('a', 64), md5(?) || md5(?), 1,
                                now() - interval '30 days', now(), now())""")) {
            // Solo hace falta el bloque: sin el grupo entero detras.
            sinReglas.execute("SET session_replication_role = replica");
            s.setObject(1, grupo);
            s.setString(2, grupo.toString());
            s.setString(3, grupo.toString());
            s.executeUpdate();
        }
        PublicadoAntesDeArrancar.publicar(
                "garantia.disolucion_cerrada",
                AGREGADO,
                "{\"disolucionId\":\"" + AGREGADO + "\",\"grupoId\":\"" + grupo
                        + "\",\"momento\":\"2026-12-01T00:00:00Z\"}");
        // Este oyente anota la disolucion, no el mensaje: es una sola vez por disolucion.
        evento = AGREGADO;
    }

    @Test
    @DisplayName("rechaza perder lo publicado antes del primer arranque: lo procesa una sola vez")
    void loProcesaUnaVez() throws Exception {
        assertThat(PublicadoAntesDeArrancar.vecesProcesado("transparencia", evento))
                .isEqualTo(1);
    }
}
