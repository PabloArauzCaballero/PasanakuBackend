package bo.aportaya.erp.infraestructura;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de erp hacia nucleo-financiero ({@code SERVICIO_ERP}, H4.S5.M1, regla
 * 98.6): cuenta de servicio en identidad (se renueva sola) o nada. Sin credencial el libro no se pregunta
 * y CU-100 no cierra ni CU-106 genera (falla cerrado). La eleccion y el ingreso por {@code POST /sesiones} son de la plataforma
 * ({@link CredencialDeServicioConfigurada}), la misma de garantia, entregas, grupos e inversiones; aca solo viven los
 * nombres de las propiedades de ESTE servicio. A medias (telefono sin clave o sin semilla TOTP) el servicio NO arranca.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.erp.nucleo-financiero.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.erp.nucleo-financiero.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.erp.nucleo-financiero.cuenta-servicio.clave}") String clave,
            @Value("${aportaya.erp.nucleo-financiero.cuenta-servicio.factor-totp-semilla:}") String semilla,
            @Value("${aportaya.servicios.credencial-obligatoria:false}") boolean obligatoria) {
        return CredencialDeServicioConfigurada.de(
                "erp", "ERP", identidad, timeout, "", telefono, clave, semilla, obligatoria);
    }
}
