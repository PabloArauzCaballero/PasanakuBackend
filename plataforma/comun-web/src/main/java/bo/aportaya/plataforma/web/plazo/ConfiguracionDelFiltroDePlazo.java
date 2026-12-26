package bo.aportaya.plataforma.web.plazo;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Solo en los servicios que declaran {@code aportaya.plazo-del-pedido}. */
@Configuration
@ConditionalOnProperty("aportaya.plazo-del-pedido")
public class ConfiguracionDelFiltroDePlazo {

    @Bean
    public FilterRegistrationBean<TomaDelPedido> tomaDelPedido() {
        var registro = new FilterRegistrationBean<>(new TomaDelPedido());
        registro.setOrder(TomaDelPedido.ORDEN);
        return registro;
    }

    @Bean
    public FilterRegistrationBean<FiltroDePlazo> filtroDePlazo(
            @Value("${aportaya.plazo-del-pedido}") Duration plazo,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errores) {
        var registro = new FilterRegistrationBean<>(new FiltroDePlazo(plazo, errores));
        registro.setOrder(FiltroDePlazo.ORDEN);
        return registro;
    }
}
