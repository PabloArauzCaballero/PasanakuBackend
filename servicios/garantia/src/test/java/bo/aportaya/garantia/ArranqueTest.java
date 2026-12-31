package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArranqueTest {

    /** Los prefijos reservados de este servicio (scripts/modelo.py). */
    private static final java.util.List<String> PREFIJOS =
            java.util.List.of("/envios-fallidos/garantia", "/garantia", "/incumplimientos", "/cobranza");

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        // F1.L1.M07: la clave de la cuenta de servicio no tiene valor por omision; vacia = sin cuenta de servicio.
        registro.add("GARANTIA_SERVICIO_CLAVE", () -> "");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Autowired
    private org.springframework.context.ApplicationContext contexto;

    @Test
    @DisplayName(
            "arranque (EJEC-19d): con el expediente automatico encendido por omision el contexto trae el consumidor y el "
                    + "titular REAL por HTTP (ya no hace falta un doble)")
    void expedienteAutomaticoEncendido() {
        assertThat(contexto.getBeansOfType(bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora.class))
                .hasSize(1);
        assertThat(contexto.getBean(bo.aportaya.garantia.dominio.puertos.TitularDelParticipante.class))
                .isInstanceOf(bo.aportaya.garantia.infraestructura.TitularDelParticipantePorHttp.class);
        assertThat(contexto.getBeansOfType(bo.aportaya.garantia.consumo.ConsumidorDeCuotasEnMoraKafka.class))
                .hasSize(1);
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
