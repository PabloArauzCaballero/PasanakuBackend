package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * El proceso levanta.
 *
 * <p>Parece poco y es lo unico que comprueba que este servicio se puede desplegar: que
 * compila no dice nada sobre si arranca. Aca se ejercitan de verdad la guardia por
 * omision —{@code TodoEndpointDecideSuAcceso} corre al iniciar y tumba el arranque si
 * algun endpoint no declara {@code @Permiso} ni {@code @Publico}—, el decodificador de
 * token y las quince rutas del contrato.
 *
 * <p>El JWKS apunta a una direccion que no existe a proposito: el decodificador la
 * resuelve la primera vez que llega un token, no al arrancar. Si algun dia arrancara
 * pidiendola, esta prueba lo diria — y seria un defecto, porque ataria el arranque de
 * los trece servicios al de identidad.
 *
 * <p>H2.S1: perfil {@code test} a proposito — {@code SegundoFactorLocal} vive detras
 * de {@code @Profile({"local","test"})}, y sin un perfil activo que lo incluya el
 * contexto no tiene ningun bean {@code SegundoFactor} para inyectar en
 * {@code BilleteraController}. Esta es la prueba que TIENE que verlo: es la unica que
 * arma el contexto completo, sin dobles.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ArranqueTest {

    /** Los prefijos reservados de este servicio (scripts/modelo.py). */
    private static final java.util.List<String> PREFIJOS = java.util.List.of(
            "/billetera",
            "/custodia",
            "/puntos-atencion",
            "/contabilidad",
            "/recargas-de-prueba",
            "/billeteras-de-socio");

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        // R10-20: sin omision en el application.yml; la prueba declara el corte como lo haria el entorno.
        registro.add("NUCLEO_STEP_UP_EXIGIDO_DESDE", () -> "2026-12-15T00:00:00Z");
        // La cuenta espejo de la custodia es del entorno. Aca alcanza con que exista:
        // lo que se comprueba es que el proceso la EXIGE para arrancar.
        registro.add("CUENTA_PUENTE_CUSTODIA", () -> "00000000-0000-0000-0000-0000000000c0");
        // El secreto de los QR internos tambien es del entorno y tambien se exige para arrancar.
        registro.add("QR_INTERNO_CLAVE", () -> "clave-de-prueba-de-los-qr-internos-0001");
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Autowired
    private bo.aportaya.nucleofinanciero.dominio.puertos.EvidenciaDeOperador evidenciaDeOperador;

    @Test
    @DisplayName(
            "arranque: R10-07 · en el perfil de pruebas (como en local) la evidencia de operador es la VALIDACION REAL")
    void evidenciaDeOperadorReal() {
        // Antes la resolvia SegundoFactorLocal: en el servidor TEST rechazaba toda evidencia real de operador.
        assertThat(evidenciaDeOperador)
                .isInstanceOf(bo.aportaya.nucleofinanciero.infraestructura.EvidenciaDeOperadorJwt.class);
    }

    @Test
    @DisplayName("arranque: el contexto levanta y toda ruta del producto cae en un prefijo reservado")
    void elContextoLevanta() {
        java.util.List<String> mapeadas = rutas.getHandlerMethods().keySet().stream()
                .filter(info -> info.getPathPatternsCondition() != null)
                .flatMap(info -> info.getPathPatternsCondition().getPatternValues().stream())
                .filter(ruta ->
                        !ruta.startsWith("/actuator") && !ruta.startsWith("/.well-known") && !ruta.equals("/error"))
                .toList();

        assertThat(mapeadas).isNotEmpty();
        assertThat(mapeadas).allSatisfy(ruta -> assertThat(PREFIJOS)
                .as("la ruta %s no cae en ningun prefijo reservado", ruta)
                .anySatisfy(prefijo -> assertThat(ruta).startsWith(prefijo)));
    }
}
