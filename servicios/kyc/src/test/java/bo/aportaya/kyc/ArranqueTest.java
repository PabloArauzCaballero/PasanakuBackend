package bo.aportaya.kyc;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * El esqueleto levanta (H4.S3.M2).
 *
 * <p>Es lo unico que comprueba que {@code kyc} se puede desplegar antes de que le llegue la
 * primera clase de {@code identidad}: que compila no dice nada sobre si arranca. Corre la
 * guardia por omision de {@code comun-web}, el decodificador de token y las sondas que el
 * {@code descriptor.yml} declara.
 *
 * <p>El JWKS apunta a una direccion que no existe a proposito, igual que en los otros
 * servicios: el decodificador la resuelve la primera vez que llega un token, no al arrancar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArranqueTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("DOCUMENTO_HUELLA_CLAVE", () -> "");
        // H4.S3.M4: el expediente guarda fotos. El almacen no se toca al arrancar, como en identidad.
        registro.add("ARCHIVOS_URL", () -> "http://archivos-de-prueba:9000");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba");
    }

    /**
     * Las rutas de {@code openapi/kyc.yaml}: las diez que se mudaron de identidad, las cuatro internas del alta, la de
     * diligencia reforzada que pregunta organizador (R-UIF-09), la de aprobadas vigentes que pregunta identidad y las dos que
     * pregunta cumplimiento (condicion 125).
     */
    private static final java.util.List<String> RUTAS_DEL_CONTRATO = java.util.List.of(
            "/envios-fallidos/kyc",
            "/usuarios/{usuarioId}/verificacion/nivel-completo",
            "/usuarios/verificaciones/correo/{verificacionId}/borrador",
            "/identidad/verificaciones",
            "/identidad/verificaciones/{verificacionId}/fotos/{cara}",
            "/identidad/verificaciones/{verificacionId}/fotos/{cara}/contenido",
            "/identidad/verificaciones/{verificacionId}/decision",
            "/usuarios/{usuarioId}/documentos",
            "/usuarios/{usuarioId}/documento/fecha-expiracion",
            "/usuarios/{usuarioId}/verificacion",
            "/usuarios/{usuarioId}/titularidad/verificacion",
            "/kyc/documentos/disponibilidad",
            "/kyc/documentos/coincidencias",
            "/kyc/documentos/sin-comparar",
            "/kyc/altas/{usuarioId}/documento",
            "/kyc/borradores/consulta",
            "/kyc/borradores/eliminacion",
            "/kyc/diligencias-reforzadas/comprobacion",
            "/kyc/documentos/comparacion",
            "/kyc/verificaciones/aprobadas-vigentes");

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @LocalServerPort
    private int puerto;

    @Test
    @DisplayName("arranque: el contexto levanta y mapea exactamente las rutas de negocio de su contrato")
    void elContextoLevantaConLasRutasDelContrato() {
        // H4.S3.M4: hasta M3 el esqueleto no mapeaba ninguna ruta y la prueba exigia la lista vacia. Con el corte la
        // misma pregunta —ninguna ruta de negocio fuera del contrato— se responde contra la lista de kyc.yaml.
        var deNegocio = rutas.getHandlerMethods().keySet().stream()
                .filter(info -> info.getPathPatternsCondition() != null)
                .flatMap(info -> info.getPathPatternsCondition().getPatternValues().stream())
                .filter(ruta ->
                        !ruta.startsWith("/actuator") && !ruta.startsWith("/.well-known") && !ruta.equals("/error"))
                .distinct()
                .toList();

        assertThat(deNegocio).containsExactlyInAnyOrderElementsOf(RUTAS_DEL_CONTRATO);
    }

    @Test
    @DisplayName("sondas: liveness y readiness responden 200 UP sin sesion, las que declara el descriptor")
    void lasSondasDelDescriptorResponden() throws Exception {
        assertThat(sondas(puerto)).containsExactly(SONDA_ARRIBA, SONDA_ARRIBA);
    }

    /**
     * En TEST el compose lo levanta con {@code svc_kyc}, y la credencial de ese rol la entrega
     * quien opera el entorno: un servicio nuevo puede desplegarse antes de tenerla. Cuatro
     * servicios esperan a que su readiness diga UP para arrancar (generar_compose.py). Si el
     * esqueleto tocara la base al iniciar, los dejaria colgados a los cuatro.
     */
    @Test
    @DisplayName("sondas: sin credencial valida de base el esqueleto arranca igual y readiness sigue UP")
    void sinRolDeBaseLasSondasSiguenArriba() throws Exception {
        var contenedor = BaseDePrueba.contenedor();
        String[] argumentos = {
            "--server.port=0",
            "--spring.datasource.url=" + contenedor.getJdbcUrl(),
            "--spring.datasource.username=svc_kyc",
            "--spring.datasource.password=no-es-la-clave",
            "--spring.kafka.bootstrap-servers=localhost:9092",
            "--aportaya.jwt.jwks-uri=http://identidad:8080/.well-known/jwks.json",
            "--SEGURIDAD_PIMIENTA=pimienta-de-prueba",
            "--DOCUMENTO_HUELLA_CLAVE=",
            "--ARCHIVOS_URL=http://archivos-de-prueba:9000",
            "--ARCHIVOS_USUARIO=prueba",
            "--ARCHIVOS_CLAVE=prueba"
        };
        try (ConfigurableApplicationContext c = new SpringApplicationBuilder(Aplicacion.class).run(argumentos)) {
            int suPuerto = Integer.parseInt(c.getEnvironment().getProperty("local.server.port"));
            assertThat(sondas(suPuerto)).containsExactly(SONDA_ARRIBA, SONDA_ARRIBA);
        }
    }

    private static final String SONDA_ARRIBA = "200 UP";

    /** Liveness y readiness, en ese orden, como «estado cuerpo-con-UP». */
    private static java.util.List<String> sondas(int puerto) throws Exception {
        var cliente =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var resultado = new java.util.ArrayList<String>();
        for (String sonda : new String[] {"/actuator/health/liveness", "/actuator/health/readiness"}) {
            var respuesta = cliente.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + sonda))
                            .timeout(Duration.ofSeconds(5))
                            .GET()
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            resultado.add(
                    respuesta.statusCode() + (respuesta.body().contains("\"status\":\"UP\"") ? " UP" : " " + sonda));
        }
        return resultado;
    }
}
