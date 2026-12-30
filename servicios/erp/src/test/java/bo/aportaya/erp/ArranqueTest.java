package bo.aportaya.erp;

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

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        // H4.S5: la clave de la cuenta de servicio no tiene valor por omision (regla 90.3.4); vacia = sin cuenta.
        registro.add("ERP_SERVICIO_CLAVE", () -> "");
        // CU-212: el almacen no contesta; sin el, erp arranca igual y lo registra (CuentaDelAlmacen).
        registro.add("ARCHIVOS_URL", () -> "http://localhost:1");
        registro.add("ARCHIVOS_USUARIO", () -> "prueba");
        registro.add("ARCHIVOS_CLAVE", () -> "prueba-sin-almacen");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping rutas;

    @Test
    @DisplayName("arranque: el contexto levanta y todas las rutas del contrato quedan mapeadas")
    void elContextoLevanta() {
        long delContrato = rutas.getHandlerMethods().keySet().stream()
                .filter(info -> info.getPathPatternsCondition() != null)
                .filter(info -> info.getPathPatternsCondition().getPatternValues().stream()
                        .anyMatch(p -> p.startsWith("/erp")))
                .count();

        // 15 operaciones + 4 lecturas del backoffice (carril A · H4/H7): ejercicios, periodo vigente,
        // periodos de un ejercicio y documento sellado del estado financiero; + 5 listados (carril A · A6):
        // partidas, ordenes de compra, facturas de proveedor, cuentas por cobrar y activos fijos.
        // Las 3 ultimas son de la cuenta bancaria del proveedor (CU-102).
        // + 10 de la empresa: libros, extractos y cruce, flujo de caja, rendiciones y contratos.
        assertThat(delContrato).isEqualTo(61);
    }
}
