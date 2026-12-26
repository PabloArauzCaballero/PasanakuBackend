package bo.aportaya.plataforma.datos;

import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.context.annotation.Bean;

/** Solo en los servicios que declaran {@code aportaya.plazo-del-pedido}. Antes que la de Spring, que cede si ya hay un gestor. */
@AutoConfiguration(before = DataSourceTransactionManagerAutoConfiguration.class)
@ConditionalOnProperty("aportaya.plazo-del-pedido")
public class ConfiguracionDePlazo {

    @Bean
    public GestorConPlazo transactionManager(DataSource fuente) {
        return new GestorConPlazo(fuente);
    }
}
