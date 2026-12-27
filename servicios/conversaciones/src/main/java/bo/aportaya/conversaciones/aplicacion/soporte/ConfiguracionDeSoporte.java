package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.dominio.soporte.HorarioDeAtencion;
import bo.aportaya.plataforma.dominio.CalendarioHabil;
import java.time.ZoneId;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(ParametrosDeSoporte.class)
class ConfiguracionDeSoporte {

    @Bean
    HorarioDeAtencion horarioDeAtencion(
            ParametrosDeSoporte p, CalendarioHabil calendario, @Value("${aportaya.zona-horaria}") String zona) {
        return new HorarioDeAtencion(Set.copyOf(p.dias()), p.desde(), p.hasta(), ZoneId.of(zona), calendario);
    }
}
