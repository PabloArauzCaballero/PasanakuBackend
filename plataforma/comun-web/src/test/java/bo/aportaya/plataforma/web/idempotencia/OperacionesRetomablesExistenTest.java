package bo.aportaya.plataforma.web.idempotencia;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class OperacionesRetomablesExistenTest {

    private static OperacionesRetomablesExisten con(String declarada) throws Exception {
        var rutas = new RequestMappingHandlerMapping();
        var opciones = new RequestMappingInfo.BuilderConfiguration();
        opciones.setPatternParser(rutas.getPatternParser());
        rutas.registerMapping(
                RequestMappingInfo.paths("/compras", "/compras/{compraId}/cancelacion")
                        .methods(RequestMethod.POST)
                        .options(opciones)
                        .build(),
                new Object(),
                Object.class.getMethod("toString"));
        var fabrica = new StaticListableBeanFactory();
        fabrica.addBean("rutas", rutas);
        return new OperacionesRetomablesExisten(
                Set.of(declarada), fabrica.getBeanProvider(RequestMappingHandlerMapping.class));
    }

    @Test
    @DisplayName("correcto: una ruta del servicio, tambien con identificador en el camino")
    void existe() throws Exception {
        for (String una : new String[] {"POST /compras", "POST /compras/{id}/cancelacion"}) {
            assertThatCode(() -> con(una).afterSingletonsInstantiated()).doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("rechaza arrancar si nombra una ruta que no existe, otro metodo o un comodin")
    void noExiste() {
        for (String mala : new String[] {"POST /compra", "PUT /compras", "POST /*"}) {
            assertThatThrownBy(() -> con(mala).afterSingletonsInstantiated())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(mala);
        }
    }
}
