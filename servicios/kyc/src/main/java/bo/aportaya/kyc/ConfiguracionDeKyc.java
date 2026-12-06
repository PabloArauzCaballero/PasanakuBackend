package bo.aportaya.kyc;

import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionIniciada;
import bo.aportaya.kyc.aplicacion.AvisoDeVerificacionResuelta;
import bo.aportaya.plataforma.dominio.Ids;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Lo que este servicio inyecta: reloj, identificadores, su outbox y los dos avisos que publica por el.
 *
 * <p>H4.S3.M4: el mismo cableado que {@code ConfiguracionDeIdentidad} (el outbox es el del esquema propio, {@code kyc}),
 * mas los avisos {@code kyc.verificacion_iniciada} y {@code kyc.verificacion_resuelta}, que se escriben en la misma
 * transaccion que el expediente.
 */
@Configuration
public class ConfiguracionDeKyc {

    @Bean
    public Reloj reloj() {
        return Reloj.delSistema();
    }

    @Bean
    public Ids ids() {
        return Ids.seguros();
    }

    @Bean
    public Outbox outbox(@Value("${aportaya.esquema}") String esquema) {
        return new Outbox(esquema);
    }

    @Bean
    public AvisoDeVerificacionResuelta avisoDeVerificacionResuelta(Outbox outbox) {
        return new AvisoDeVerificacionResuelta(outbox);
    }

    @Bean
    public AvisoDeVerificacionIniciada avisoDeVerificacionIniciada(Outbox outbox) {
        return new AvisoDeVerificacionIniciada(outbox);
    }
}
