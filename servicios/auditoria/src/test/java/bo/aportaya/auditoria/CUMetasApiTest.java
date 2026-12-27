package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * CU-98 · D1 por la API: el servicio entero, con su rol en la base. <b>Doble declarado (regla 65):</b> la sesion; el token
 * dice quien es y que permisos trae.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(CUMetasApiTest.Sesion.class)
class CUMetasApiTest {

    private static final String BASE = "metas_api";
    private static final UUID JEFA = UUID.fromString("00000000-0000-4000-8000-000000000981");
    private static final UUID DIRECCION = UUID.fromString("00000000-0000-4000-8000-000000000982");
    private static final String CODIGO = "META_POR_API";
    private static final Pattern ID = Pattern.compile("\"id\":\"([0-9a-f-]{36})\"");

    @DynamicPropertySource
    static void baseReal(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", () -> {
            String url = BaseDePrueba.otraBase(BASE);
            sembrar(url, contenedor.getUsername(), contenedor.getPassword());
            return url;
        });
        registro.add("spring.datasource.password", () -> "sintetica-de-prueba");
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @LocalServerPort
    private int puerto;

    private final HttpClient cliente =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Test
    @DisplayName("una meta se propone y la aprueba otra persona antes del periodo; de uno empezado se rechaza")
    void antesDelPeriodo() throws IOException, InterruptedException {
        var mes = YearMonth.now(ZoneId.of("America/La_Paz"));

        var empezado = proponer(JEFA + "|TABLERO_COMPARTIR,TABLERO_RIESGOS_VER", mes.toString());
        assertThat(empezado.statusCode()).isEqualTo(422);
        assertThat(empezado.body()).contains("AP-CU98-08");

        var propuesta = proponer(
                JEFA + "|TABLERO_COMPARTIR,TABLERO_RIESGOS_VER",
                mes.plusMonths(1).toString());
        assertThat(propuesta.statusCode()).as(propuesta.body()).isEqualTo(200);
        var hallado = ID.matcher(propuesta.body());
        assertThat(hallado.find()).isTrue();
        String id = hallado.group(1);

        // Sin el permiso de aprobar; y con el, quien la propuso.
        assertThat(aprobar(DIRECCION + "|TABLERO_RIESGOS_VER,TABLERO_COMPARTIR", id)
                        .statusCode())
                .isEqualTo(403);
        var suya = aprobar(JEFA + "|TABLERO_META_APROBAR,TABLERO_RIESGOS_VER", id);
        assertThat(suya.statusCode()).isEqualTo(403);
        assertThat(suya.body()).contains("AP-CU98-11");
        // De un area que no ve: como si no existiera.
        assertThat(aprobar(DIRECCION + "|TABLERO_META_APROBAR,TABLERO_COMERCIAL_VER", id)
                        .statusCode())
                .isEqualTo(404);

        var aprobada = aprobar(DIRECCION + "|TABLERO_META_APROBAR,TABLERO_RIESGOS_VER", id);
        assertThat(aprobada.statusCode()).as(aprobada.body()).isEqualTo(200);
        assertThat(aprobada.body()).contains("\"aprobada\":true");

        assertThat(proponer(
                                DIRECCION + "|TABLERO_RIESGOS_VER",
                                mes.plusMonths(2).toString())
                        .statusCode())
                .as("proponer exige TABLERO_COMPARTIR")
                .isEqualTo(403);
    }

    private HttpResponse<String> proponer(String sesion, String periodo) throws IOException, InterruptedException {
        return mandar(
                sesion,
                "/indicadores/metas",
                "{\"codigo\":\"" + CODIGO + "\",\"unidad\":\"BOB\",\"periodo\":\"" + periodo + "\",\"valor\":\"5\"}");
    }

    private HttpResponse<String> aprobar(String sesion, String id) throws IOException, InterruptedException {
        return mandar(sesion, "/indicadores/metas/" + id + "/aprobacion", "{\"version\":1}");
    }

    private HttpResponse<String> mandar(String sesion, String ruta, String cuerpo)
            throws IOException, InterruptedException {
        var pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Authorization", "Bearer " + sesion.replace("|", ".").replace(",", "."))
                .header("Content-Type", "application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();
        return cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
    }

    private static void sembrar(String url, String usuario, String clave) {
        try (var conexion = DriverManager.getConnection(url, usuario, clave);
                var orden = conexion.createStatement()) {
            for (var persona : List.of(JEFA, DIRECCION)) {
                orden.execute("INSERT INTO identidad.usuario (id, codigo_publico, nombres, apellidos, telefono_e164,"
                        + " fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro) VALUES ('"
                        + persona
                        + "', '" + persona.toString().substring(24) + "', 'Meta', 'Prueba', '+59100000"
                        + persona.toString().substring(33) + "', DATE '1990-01-01', 'ACTIVO', 'BASICO', 'es',"
                        + " 'America/La_Paz', now()) ON CONFLICT DO NOTHING");
            }
            orden.execute("ALTER ROLE svc_auditoria LOGIN PASSWORD 'sintetica-de-prueba'");
            orden.execute("INSERT INTO auditoria.definicion_indicador (codigo, version, familia, dueno_familia,"
                    + " sentido_meta, formula, fuente, minimo_casos, vigente_desde) VALUES ('" + CODIGO
                    + "', 'v1', 'RIESGO', 'Riesgos', 'MENOR_ES_MEJOR', 'prueba', 'prueba', 0, now() - interval '1 year')"
                    + " ON CONFLICT DO NOTHING");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    @TestConfiguration
    static class Sesion {

        /** El token de prueba es {@code persona.PERMISO.PERMISO}. */
        @Bean
        @Primary
        JwtDecoder sesionDelToken() {
            return token -> {
                var partes = List.of(token.split("\\."));
                return Jwt.withTokenValue(token)
                        .header("alg", "none")
                        .subject(partes.getFirst())
                        .issuedAt(Instant.now().minusSeconds(5))
                        .expiresAt(Instant.now().plusSeconds(600))
                        .claim("rol", "BACKOFFICE")
                        .claim("permisos", partes.subList(1, partes.size()))
                        .claim("sesion_id", UUID.randomUUID().toString())
                        .build();
            };
        }
    }
}
