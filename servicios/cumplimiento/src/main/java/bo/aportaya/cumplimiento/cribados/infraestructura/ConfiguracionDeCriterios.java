package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDeCotejo;
import bo.aportaya.cumplimiento.cribados.dominio.CriteriosDelCribado;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** La configuracion reservada se lee y se valida al arrancar: mal escrita, el servicio NO arranca. */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionDeCriterios {

    @Bean
    CriteriosDelCribado criteriosDelCribado(
            @Value("${cumplimiento.cribado.criterios.umbral-similitud:}") String umbral,
            @Value("${cumplimiento.cribado.criterios.reglas-fuerte:}") String fuerte,
            @Value("${cumplimiento.cribado.criterios.reglas-revisar:}") String aRevisar,
            @Value("${cumplimiento.cribado.criterios.palabras-sin-peso:}") String palabras,
            @Value("${cumplimiento.cribado.criterios.vigencia-descarte-dias:}") String vigenciaDias) {
        return new CriteriosDelCribado(CriteriosDeCotejo.leer(umbral, fuerte, aRevisar, palabras, vigenciaDias));
    }
}
