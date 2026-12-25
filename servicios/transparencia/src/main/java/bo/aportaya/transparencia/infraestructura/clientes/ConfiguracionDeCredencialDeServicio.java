package bo.aportaya.transparencia.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de transparencia hacia nucleo-financiero y aportes ({@code SERVICIO_TRANSPARENCIA}, F4.L5.M52,
 * regla 98.6): cuenta de servicio en identidad (se renueva sola) o nada. Sin credencial el mayor no se pregunta y
 * CU-72 no sella desde el mayor (falla cerrado). La eleccion y el ingreso por {@code POST /sesiones} son de la
 * plataforma ({@link CredencialDeServicioConfigurada}), la misma de erp, garantia, entregas, grupos e inversiones; aca solo
 * viven los nombres de las propiedades de ESTE servicio. A medias (telefono sin clave o sin semilla TOTP) el servicio NO
 * arranca.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.transparencia.mayor.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.transparencia.mayor.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.transparencia.mayor.cuenta-servicio.clave}") String clave,
            @Value("${aportaya.transparencia.mayor.cuenta-servicio.factor-totp-semilla:}") String semilla,
            @Value("${aportaya.servicios.credencial-obligatoria:false}") boolean obligatoria) {
        return CredencialDeServicioConfigurada.de(
                "transparencia", "TRANSPARENCIA", identidad, timeout, "", telefono, clave, semilla, obligatoria);
    }
}
