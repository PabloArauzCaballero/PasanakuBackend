package bo.aportaya.organizador.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de organizador hacia kyc ({@code SERVICIO_ORGANIZADOR}, R-UIF-09, regla 98.6): cuenta de
 * servicio en identidad (se renueva sola) o nada. Sin credencial la diligencia reforzada no se puede comprobar y CU-90 no
 * acepta postulaciones (falla cerrado, AP-CU90-07). Mismo patron que publicidad: la eleccion y el ingreso por
 * {@code POST /sesiones} son de la plataforma ({@link CredencialDeServicioConfigurada}); aca solo viven los nombres de
 * las propiedades de ESTE servicio. A medias el servicio NO arranca.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.organizador.kyc.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.organizador.kyc.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.organizador.kyc.cuenta-servicio.clave}") String clave,
            @Value("${aportaya.organizador.kyc.cuenta-servicio.factor-totp-semilla:}") String semilla) {
        return CredencialDeServicioConfigurada.de(
                "organizador", "ORGANIZADOR", identidad, timeout, "", telefono, clave, semilla);
    }
}
