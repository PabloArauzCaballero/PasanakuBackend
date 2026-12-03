package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de publicidad hacia organizador ({@code SERVICIO_PUBLICIDAD}, H4.S5.M3, regla 98.6):
 * cuenta de servicio en identidad (se renueva sola) o nada. Sin credencial el estado del organizador no se pregunta:
 * CU-110 no da de alta a un organizador y CU-112 no deja moderar la pieza de un organizador (falla cerrado). La
 * eleccion y el ingreso por {@code POST /sesiones} son de la plataforma ({@link CredencialDeServicioConfigurada}); aca
 * solo viven los nombres de las propiedades de ESTE servicio. A medias el servicio NO arranca.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.publicidad.organizadores.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.publicidad.organizadores.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.publicidad.organizadores.cuenta-servicio.clave:}") String clave,
            @Value("${aportaya.publicidad.organizadores.cuenta-servicio.factor-totp-semilla:}") String semilla) {
        return CredencialDeServicioConfigurada.de(
                "publicidad", "PUBLICIDAD", identidad, timeout, "", telefono, clave, semilla);
    }
}
