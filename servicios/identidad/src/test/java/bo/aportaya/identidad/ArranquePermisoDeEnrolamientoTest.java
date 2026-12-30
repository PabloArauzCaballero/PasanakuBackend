package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.AlcanceDeCuenta;
import bo.aportaya.identidad.infraestructura.TokensDeCuentaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * CU-194 · Un permiso de enrolamiento VIVO no abre ninguna otra ruta. Contexto completo, servidor HTTP y decodificador
 * reales: se recorren todas las rutas que piden permiso, asi que una ruta nueva queda cubierta sin tocar esta prueba.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArranquePermisoDeEnrolamientoTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_identidad");
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
        // F1.L4.M03: la prueba es un entorno descartable (clave de firma en memoria) y la
        // clave de invitaciones se valida al arrancar.
        registro.add("aportaya.entorno.descartable", () -> "true");
        registro.add("INVITACIONES_CLAVE", () -> "invitaciones-sinteticas-de-prueba-0000000000");
        // Llave SINTETICA de prueba para el secreto TOTP (F1.S3.M2): sin ella el contexto no arranca.
        registro.add("MFA_LLAVES", () -> "1:llave-sintetica-de-prueba-de-32-caracteres-o-mas");
        registro.add("MFA_LLAVE_VIGENTE", () -> "1");
        // REV-13 B7: obligatoria y sin valor por omision. Fecha SINTETICA de prueba (la real la decide Pablo, P-18).
        registro.add("IDENTIDAD_STEP_UP_V1_HASTA", () -> "2026-12-15T00:00:00Z");
        // El servidor de archivos: desde que el alta sube la foto del carnet, el contexto
        // no levanta sin estas tres. Apuntan a un MinIO que no existe a proposito — esta
        // prueba comprueba que el contexto ARRANCA, no que se pueda guardar un archivo.
        registro.add("ARCHIVOS_URL", () -> "http://archivos-de-prueba:9000");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    @Autowired
    private TestRestTemplate cliente;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Autowired
    private TokensDeCuentaRepositorio tokens;

    @Autowired
    private Datos datos;

    @Autowired
    private PlatformTransactionManager gestor;

    /** La del dueno: fixturas y lecturas de control. El codigo bajo prueba entra con el rol del servicio (ADR-093). */
    private final org.jooq.DSLContext dsl = org.jooq.impl.DSL.using(
            bo.aportaya.plataforma.pruebas.ComoElServicio.dueno(), org.jooq.SQLDialect.POSTGRES);

    @Test
    @DisplayName(
            "CU-194 · con el permiso como Bearer, todas las rutas protegidas responden 401; solo enrolar lo acepta")
    void soloSirveParaEnrolar() {
        String permiso = permisoVivo();
        List<String> abiertas = new ArrayList<>();
        int probadas = 0;
        for (var ruta : rutas.getHandlerMethods().entrySet()) {
            var metodo = ruta.getValue();
            boolean cerrada = AnnotatedElementUtils.hasAnnotation(metodo.getMethod(), Permiso.class)
                    || AnnotatedElementUtils.hasAnnotation(metodo.getBeanType(), Permiso.class);
            if (!cerrada) {
                continue;
            }
            for (String patron : ruta.getKey().getPatternValues()) {
                for (var verbo : ruta.getKey().getMethodsCondition().getMethods()) {
                    String camino =
                            patron.replaceAll("\\{[^/]+}", UUID.randomUUID().toString());
                    var estado = cliente.exchange(
                                    camino, HttpMethod.valueOf(verbo.name()), pedido("{}", permiso), String.class)
                            .getStatusCode();
                    probadas++;
                    if (estado.value() != HttpStatus.UNAUTHORIZED.value()) {
                        abiertas.add(verbo + " " + patron + " -> " + estado);
                    }
                }
            }
        }
        assertThat(abiertas).isEmpty();
        assertThat(probadas).as("rutas protegidas recorridas").isGreaterThan(50);

        var renovar = cliente.postForEntity(
                "/sesion/refrescar", pedido("{\"refresco\":\"" + permiso + "\"}", null), String.class);
        assertThat(renovar.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        var enrolar = cliente.postForEntity(
                "/cuenta/invitacion/factor", pedido("{\"token\":\"" + permiso + "\"}", null), String.class);
        assertThat(enrolar.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private static HttpEntity<String> pedido(String cuerpo, String bearer) {
        var cabeceras = new HttpHeaders();
        cabeceras.setContentType(MediaType.APPLICATION_JSON);
        cabeceras.set("Idempotency-Key", UUID.randomUUID().toString());
        if (bearer != null) {
            cabeceras.setBearerAuth(bearer);
        }
        return new HttpEntity<>(cuerpo, cabeceras);
    }

    private String permisoVivo() {
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return new TransactionTemplate(gestor)
                .execute(e -> datos.conContexto(ctx, d -> {
                    UUID usuario = new FixturaDeIdentidad(dsl)
                            .usuario("+59178"
                                    + (100000
                                            + java.util.concurrent.ThreadLocalRandom.current()
                                                    .nextInt(900000)));
                    d.execute(
                            """
                    INSERT INTO identidad.politica_token
                        (proposito, ttl_segundos, longitud_codigo, max_intentos_validacion, max_reenvios_por_hora,
                         cooldown_reenvio_segundos, max_emisiones_por_dia, canales_permitidos, exige_dispositivo_conocido,
                         invalida_anteriores, vigente_desde)
                    VALUES ('ENROLAMIENTO_FACTOR', 600, 32, 5, 0, 0, 20, 'RESPUESTA_HTTPS', false, true,
                            '2026-01-01T00:00:00-04:00'::timestamptz)
                    ON CONFLICT (proposito, vigente_desde) DO NOTHING
                    """);
                    return tokens.emitir(
                                    d,
                                    usuario,
                                    AlcanceDeCuenta.ENROLAR,
                                    "operador@example.test",
                                    OffsetDateTime.now(),
                                    "127.0.0.1",
                                    "prueba",
                                    UUID.randomUUID())
                            .token();
                }));
    }
}
