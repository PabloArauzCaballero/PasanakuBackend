package bo.aportaya.kyc.infraestructura.clientes;

import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicioConfigurada;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * H4.S3.M4 (AMB-F10) · la credencial de servicio de kyc hacia identidad ({@code SERVICIO_KYC}): cuenta de servicio en
 * identidad (se renueva sola), un token ya emitido, o nada (las lecturas del titular fallan con {@code AP-CU01-13}).
 * Mismo patron que la de entregas; la eleccion y el ingreso por {@code POST /sesiones} son de la plataforma, aca solo
 * viven los nombres de las propiedades de ESTE servicio.
 */
@Configuration
class ConfiguracionDeCredencialDeServicio {

    @Bean
    CredencialDeServicio credencialDeServicio(
            @Value("${aportaya.servicios.identidad}") URI identidad,
            @Value("${aportaya.kyc.identidad.timeout:PT3S}") Duration timeout,
            @Value("${aportaya.kyc.identidad.credencial-servicio:}") String tokenEmitido,
            @Value("${aportaya.kyc.identidad.cuenta-servicio.telefono:}") String telefono,
            @Value("${aportaya.kyc.identidad.cuenta-servicio.clave:}") String clave,
            @Value("${aportaya.kyc.identidad.cuenta-servicio.factor-totp-semilla:}") String semilla,
            @Value("${aportaya.servicios.credencial-obligatoria:false}") boolean obligatoria) {
        return CredencialDeServicioConfigurada.de(
                "kyc", "KYC", identidad, timeout, tokenEmitido, telefono, clave, semilla, obligatoria);
    }
}
