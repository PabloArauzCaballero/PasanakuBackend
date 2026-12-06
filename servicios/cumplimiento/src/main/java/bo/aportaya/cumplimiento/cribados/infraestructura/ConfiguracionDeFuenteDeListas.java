package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Que {@link FuenteDeListas} usa el servicio (R0-H2). Por defecto, {@link FuenteDeListasNoConfigurada}: falla cerrado.
 * El doble declarado ({@link FuenteDeListasDoble}) solo con {@code cumplimiento.cribado.doble.habilitado=true}, que
 * {@code application.yml} enciende unicamente en el perfil {@code local}; al arrancar con el doble se avisa en el log.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionDeFuenteDeListas {

    private static final Logger LOG = LoggerFactory.getLogger(ConfiguracionDeFuenteDeListas.class);

    @Bean
    FuenteDeListas fuenteDeListas(
            @Value("${cumplimiento.cribado.doble.habilitado:false}") boolean habilitado,
            @Value("${cumplimiento.cribado.doble.disponible:true}") boolean disponible,
            @Value("${cumplimiento.cribado.doble.version:DOBLE-DECLARADO-A2-11}") String version,
            @Value("${cumplimiento.cribado.doble.registros:}") String registros) {
        return elegir(habilitado, disponible, version, registros);
    }

    public static FuenteDeListas elegir(boolean habilitado, boolean disponible, String version, String registros) {
        if (!habilitado) {
            return new FuenteDeListasNoConfigurada();
        }
        LOG.warn(
                "Cribado de contrapartes contra el DOBLE DECLARADO de listas (version {}): solo para local y pruebas",
                version);
        return new FuenteDeListasDoble(disponible, version, registros);
    }
}
