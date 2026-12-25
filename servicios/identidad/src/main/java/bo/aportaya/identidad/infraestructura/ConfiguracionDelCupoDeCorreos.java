package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.RepartoDeCorreos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Los topes del cupo de correos. Un valor imposible impide arrancar (regla 90.3.4). */
@Configuration
class ConfiguracionDelCupoDeCorreos {

    @Bean
    RepartoDeCorreos repartoDeCorreos(
            @Value("${aportaya.correo.cupo.alta}") int alta,
            @Value("${aportaya.correo.cupo.recuperacion}") int recuperacion,
            @Value("${aportaya.correo.cupo.ingreso}") int ingreso,
            @Value("${aportaya.correo.cupo.interno}") int interno,
            @Value("${aportaya.correo.cupo.por-persona}") int porPersona,
            @Value("${aportaya.correo.cupo.alta-por-red}") int porRed,
            @Value("${aportaya.correo.cupo.aviso-por-ciento}") int avisoPorCiento) {
        return new RepartoDeCorreos(alta, recuperacion, ingreso, interno, porPersona, porRed, avisoPorCiento);
    }
}
