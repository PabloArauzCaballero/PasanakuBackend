package bo.aportaya.aportes.infraestructura.pasarela;

import bo.aportaya.plataforma.dominio.InterruptorDeDineroReal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

/**
 * Lee el interruptor de dinero real del servidor (D30). Fuera de {@code local} y {@code test} la propiedad
 * {@value InterruptorDeDineroReal#PROPIEDAD} es OBLIGATORIA: si falta o no es {@code true}/{@code false}, el
 * arranque falla (regla 90.3.4). En {@code local} y {@code test} omitida significa apagado: un desarrollador no
 * puede prender dinero real por olvido.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionDeDineroReal {

    @Bean
    InterruptorDeDineroReal interruptorDeDineroReal(
            @Value("${" + InterruptorDeDineroReal.PROPIEDAD + ":}") String valor, Environment entorno) {
        boolean soloDesarrollo = entorno.acceptsProfiles(Profiles.of("local", "test"));
        if (soloDesarrollo && (valor == null || valor.isBlank())) {
            return InterruptorDeDineroReal.apagado();
        }
        return InterruptorDeDineroReal.desde(valor);
    }
}
