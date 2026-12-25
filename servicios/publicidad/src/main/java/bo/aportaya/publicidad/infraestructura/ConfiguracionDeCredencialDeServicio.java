package bo.aportaya.publicidad.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de publicidad ({@code SERVICIO_PUBLICIDAD}, regla 98.6) hacia otros servicios (hoy la
 * billetera): cuenta de servicio en identidad (se renueva sola) o nada. Sin credencial la llamada falla cerrado. Hasta
 * D25 (2026-12-10) tambien la usaba hacia organizador; ya no. La
 * eleccion y el ingreso por {@code POST /sesiones} son de la plataforma ({@link CredencialDeServicioConfigurada}); aca
 * solo viven los nombres de las propiedades de ESTE servicio. A medias el servicio NO arranca.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.publicidad.servicio.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.publicidad.servicio.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.publicidad.servicio.cuenta-servicio.clave}") String clave,
            @Value("${aportaya.publicidad.servicio.cuenta-servicio.factor-totp-semilla:}") String semilla,
            @Value("${aportaya.servicios.credencial-obligatoria:false}") boolean obligatoria) {
        return CredencialDeServicioConfigurada.de(
                "publicidad", "PUBLICIDAD", identidad, timeout, "", telefono, clave, semilla, obligatoria);
    }
}
