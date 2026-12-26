package bo.aportaya.nucleofinanciero.socios.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de nucleo hacia publicidad ({@code SERVICIO_NUCLEO_FINANCIERO}, ADR-065): cuenta de servicio
 * en identidad (se renueva sola), un token ya emitido, o nada — y sin credencial la billetera del socio responde 503
 * (falla cerrado). La eleccion y el ingreso por {@code POST /sesiones} son de la plataforma; aca solo viven los nombres
 * de las propiedades. Una cuenta de servicio a medias no arranca (regla 90.3.4, lo hace {@code CredencialDeServicioConfigurada}).
 */
@Configuration
public class ConfiguracionDeSocios {

    public static final String CREDENCIAL = "credencialHaciaPublicidad";

    @Bean(CREDENCIAL)
    @Qualifier(CREDENCIAL)
    CredencialDeServicio credencialHaciaPublicidad(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.socios.publicidad.timeout:PT2S}") Duration timeout,
            @Value("${aportaya.socios.publicidad.credencial-servicio:${NUCLEO_FINANCIERO_SERVICIO_TOKEN:}}")
                    String tokenEmitido,
            @Value("${aportaya.socios.publicidad.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.socios.publicidad.cuenta-servicio.clave:${NUCLEO_FINANCIERO_SERVICIO_CLAVE:}}")
                    String clave,
            @Value("${aportaya.socios.publicidad.cuenta-servicio.factor-totp-semilla:}") String semilla,
            @Value("${aportaya.servicios.credencial-obligatoria:false}") boolean obligatoria) {
        return CredencialDeServicioConfigurada.de(
                "nucleo-financiero",
                "NUCLEO_FINANCIERO",
                identidad,
                timeout,
                tokenEmitido,
                telefono,
                clave,
                semilla,
                obligatoria);
    }
}
