package bo.aportaya.aportes.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * La credencial de servicio de aportes hacia nucleo-financiero ({@code SERVICIO_APORTES}, H3.S1.M5, regla 98.6): cuenta de
 * servicio en identidad (se renueva sola) o nada. Sin credencial el saldo del pozo no se pregunta y el recaudo del periodo
 * no se informa (falla cerrado, 503). La eleccion y el ingreso por {@code POST /sesiones} son de la plataforma
 * ({@link CredencialDeServicioConfigurada}), la misma de erp, garantia, entregas y transparencia; aca solo viven los
 * nombres de las propiedades de ESTE servicio. A medias (telefono sin clave o sin semilla TOTP) el servicio NO arranca.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.aportes.mayor.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.aportes.mayor.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.aportes.mayor.cuenta-servicio.clave:}") String clave,
            @Value("${aportaya.aportes.mayor.cuenta-servicio.factor-totp-semilla:}") String semilla,
            @Value("${aportaya.servicios.credencial-obligatoria:false}") boolean obligatoria) {
        return CredencialDeServicioConfigurada.de(
                "aportes", "APORTES", identidad, timeout, "", telefono, clave, semilla, obligatoria);
    }
}
