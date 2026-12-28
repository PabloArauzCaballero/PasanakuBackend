package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.PublicadoAntesDeArrancar;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Los pactos {@code erp-publicidad-*.json} del lado de publicidad: el proceso real, con Kafka y PostgreSQL. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.application.name=publicidad-avisos-de-erp")
@DirtiesContext
class CU114AvisosDeErpKafkaTest {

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
        registro.add("PUBLICIDAD_SERVICIO_CLAVE", () -> "");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    @ParameterizedTest
    @ValueSource(strings = {"erp-publicidad-nota-emitida", "erp-publicidad-cuenta-anulada"})
    @DisplayName(
            "Dado un aviso de erp de que la cuenta de una factura dejó de cobrar · Cuando llega por Kafka, repetido · Entonces la factura queda confirmada una sola vez")
    void pacto(String nombre) throws Exception {
        JsonNode pacto = leer(nombre);
        JsonNode ejemplo = pacto.get("ejemplo");
        UUID factura = UUID.fromString(ejemplo.get("facturaPublicidadId").asText());
        UUID cuenta = UUID.fromString(ejemplo.get("cuentaPorCobrarId").asText());
        sembrarFactura(factura);

        PublicadoAntesDeArrancar.publicar(pacto.get("tipo").asText(), cuenta, ejemplo.toString());

        Instant limite = Instant.now().plusSeconds(60);
        while (acreditadas(cuenta, factura) == 0 && Instant.now().isBefore(limite)) {
            Thread.sleep(200);
        }
        assertThat(acreditadas(cuenta, factura)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una factura cobrada · Cuando erp avisa por Kafka que se anuló el cobro · Entonces queda sin cobros")
    void sinCobros() throws Exception {
        JsonNode pacto = leer("erp-publicidad-cuenta-sin-cobros");
        JsonNode ejemplo = pacto.get("ejemplo");
        UUID factura = UUID.fromString(ejemplo.get("facturaPublicidadId").asText());
        UUID cuenta = UUID.fromString(ejemplo.get("cuentaPorCobrarId").asText());
        sembrarFactura(factura);
        ejecutar(
                "INSERT INTO publicidad.cobro_de_factura_publicidad (id, factura_publicidad_id, cobrado_en) VALUES (?, ?, now())",
                cuenta,
                factura);

        PublicadoAntesDeArrancar.publicar(pacto.get("tipo").asText(), cuenta, ejemplo.toString());

        Instant limite = Instant.now().plusSeconds(60);
        while (cobradas(cuenta) == 1 && Instant.now().isBefore(limite)) {
            Thread.sleep(200);
        }
        assertThat(cobradas(cuenta)).isZero();
    }

    private static void ejecutar(String sql, Object... valores) throws SQLException {
        try (var c = BaseDePrueba.conexion();
                var s = c.prepareStatement(sql)) {
            for (int i = 0; i < valores.length; i++) {
                s.setObject(i + 1, valores[i]);
            }
            s.executeUpdate();
        }
    }

    private static int cobradas(UUID cuenta) throws SQLException {
        try (var c = BaseDePrueba.conexion();
                var s = c.prepareStatement(
                        "SELECT count(*) FROM publicidad.cobro_de_factura_publicidad WHERE id = ? AND cobrado_en IS NOT NULL")) {
            s.setObject(1, cuenta);
            try (var r = s.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }

    private static JsonNode leer(String nombre) throws IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (raiz != null && !Files.isDirectory(raiz.resolve("contratos/pactos"))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve("contratos/pactos/" + nombre + ".json")));
    }

    /** Sin su anunciante: aca solo hace falta que la factura exista. */
    private static void sembrarFactura(UUID factura) throws SQLException {
        try (var c = BaseDePrueba.conexion()) {
            c.setAutoCommit(false);
            try (var rol = c.createStatement();
                    var s = c.prepareStatement(
                            """
                            INSERT INTO publicidad.factura_publicidad
                                (id, cuenta_publicitaria_id, periodo, monto_total, moneda, estado, generada_en)
                            VALUES (?, gen_random_uuid(), '2026-01', 1, 'BOB', 'GENERADA', now())
                            ON CONFLICT (id) DO NOTHING
                            """)) {
                rol.execute("SET LOCAL session_replication_role = replica");
                s.setObject(1, factura);
                s.executeUpdate();
            }
            c.commit();
        }
    }

    private static int acreditadas(UUID cuenta, UUID factura) throws SQLException {
        try (var c = BaseDePrueba.conexion();
                var s = c.prepareStatement(
                        """
                        SELECT count(*) FROM publicidad.cobro_de_factura_publicidad
                         WHERE id = ? AND factura_publicidad_id = ? AND acreditada_en IS NOT NULL
                        """)) {
            s.setObject(1, cuenta);
            s.setObject(2, factura);
            try (var r = s.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }
}
