package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.Arrays;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;

/**
 * Condicion 238: este servicio rechaza campos desconocidos, y {@code aportes} mandaba uno de mas. El cierre diario fallaba
 * siempre. Que el otro agregue un campo a su respuesta no puede romper a quien la lee (regla 98.1.3).
 */
class LectoresDeOtrosServiciosTest {

    @Test
    @DisplayName("cada respuesta que se lee de otro servicio acepta los campos que no conoce")
    void aceptanCamposNuevos() throws ClassNotFoundException {
        var buscador = new ClassPathScanningCandidateComponentProvider(false);
        buscador.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*PorHttp")));
        var clientes = buscador.findCandidateComponents("bo.aportaya.nucleofinanciero");
        assertThat(clientes).hasSizeGreaterThanOrEqualTo(8);
        for (var cliente : clientes) {
            assertThat(Arrays.stream(Class.forName(cliente.getBeanClassName()).getDeclaredClasses())
                            .filter(Class::isRecord)
                            // Lo que se manda, no lo que se lee.
                            .filter(c -> !"Pedido".equals(c.getSimpleName()))
                            .filter(c -> !c.isAnnotationPresent(JsonIgnoreProperties.class)
                                    || !c.getAnnotation(JsonIgnoreProperties.class)
                                            .ignoreUnknown()))
                    .as(cliente.getBeanClassName())
                    .isEmpty();
        }
    }
}
