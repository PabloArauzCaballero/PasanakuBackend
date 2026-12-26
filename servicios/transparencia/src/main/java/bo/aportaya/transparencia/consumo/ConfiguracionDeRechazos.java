package bo.aportaya.transparencia.consumo;

import bo.aportaya.transparencia.dominio.puertos.HechosRechazados;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;

/**
 * CU-72 · un pedido que el dueno rechaza no se reintenta: va derecho a la cola muerta, donde alguien lo ve. Reintentarlo un
 * minuto solo demora a los avisos de los demas grupos que vienen detras en la misma particion.
 */
@Configuration
public class ConfiguracionDeRechazos {

    @Autowired
    void noReintentar(ObjectProvider<CommonErrorHandler> manejador) {
        if (manejador.getIfAvailable() instanceof DefaultErrorHandler deLaPlataforma) {
            deLaPlataforma.addNotRetryableExceptions(HechosRechazados.class);
        }
    }
}
