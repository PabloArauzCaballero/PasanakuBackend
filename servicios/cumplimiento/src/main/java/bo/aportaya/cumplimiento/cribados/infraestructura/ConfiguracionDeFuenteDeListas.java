package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Que {@link FuenteDeListas} usa el servicio (R0-H2). Por defecto, {@link FuenteDeListasNoConfigurada}: falla cerrado.
 * El doble declarado ({@link FuenteDeListasDoble}) solo con la variable {@code CRIBADO_LISTAS_SIMULADAS=true}; ningun
 * perfil lo enciende por su cuenta, y al arrancar con el se avisa en el log.
 *
 * <p>Con el doble pedido en un perfil que no
 * es local o test, o junto a production o staging, el servicio NO arranca. Daria por limpia a una empresa real.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionDeFuenteDeListas {

    private static final Logger LOG = LoggerFactory.getLogger(ConfiguracionDeFuenteDeListas.class);

    @Bean
    FuenteDeListas fuenteDeListas(
            @Value("${cumplimiento.cribado.doble.habilitado:false}") boolean habilitado,
            @Value("${cumplimiento.cribado.doble.disponible:true}") boolean disponible,
            @Value("${cumplimiento.cribado.doble.version:DOBLE-DECLARADO-A2-11}") String version,
            @Value("${cumplimiento.cribado.doble.registros:}") String registros,
            @Value("${cumplimiento.cribado.doble.sin-respuesta:}") String sinRespuesta,
            Environment entorno) {
        if (habilitado && !entorno.acceptsProfiles(Profiles.of("(local | test) & !production & !staging"))) {
            throw new IllegalStateException(
                    "CRIBADO_LISTAS_SIMULADAS: las listas simuladas solo se admiten en local o test");
        }
        return elegir(habilitado, disponible, version, registros, sinRespuesta);
    }

    public static FuenteDeListas elegir(
            boolean habilitado, boolean disponible, String version, String registros, String sinRespuesta) {
        if (!habilitado) {
            return new FuenteDeListasNoConfigurada();
        }
        LOG.warn(
                "Cribado de contrapartes contra el DOBLE DECLARADO de listas (version {}): solo para local y pruebas",
                version);
        return new FuenteDeListasDoble(disponible, version, registros, sinRespuesta);
    }
}
