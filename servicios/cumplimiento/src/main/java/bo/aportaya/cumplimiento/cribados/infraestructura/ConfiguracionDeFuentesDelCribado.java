package bo.aportaya.cumplimiento.cribados.infraestructura;

import bo.aportaya.cumplimiento.cribados.dominio.DocumentosEnKyc;
import bo.aportaya.cumplimiento.cribados.dominio.PersonasDeIdentidad;
import bo.aportaya.plataforma.web.clientes.ClienteConCircuito;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * De donde salen el nombre y el documento de las personas. Sin la cuenta de servicio de cumplimiento no hay con que preguntar: el
 * control no se puede encender, y si se preguntara quedaria pendiente, nunca limpio.
 */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionDeFuentesDelCribado {

    @Bean
    PersonasDeIdentidad personasDeIdentidad(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.identidad}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio credencial,
            @Value("${aportaya.cumplimiento.nucleo-financiero.cuenta-servicio.telefono:}") String cuenta) {
        return new PersonasDeIdentidadPorHttp(
                new PreguntaDelCribado(
                        new ClienteConCircuito(constructor, url, "identidad-cribado", circuito),
                        credencial,
                        "identidad"),
                !cuenta.isBlank());
    }

    @Bean
    DocumentosEnKyc documentosEnKyc(
            RestClient.Builder constructor,
            @Value("${aportaya.servicios.kyc}") String url,
            ConfiguracionDeCircuito circuito,
            CredencialDeServicio credencial,
            @Value("${aportaya.cumplimiento.nucleo-financiero.cuenta-servicio.telefono:}") String cuenta) {
        return new DocumentosEnKycPorHttp(
                new PreguntaDelCribado(
                        new ClienteConCircuito(constructor, url, "kyc-cribado", circuito), credencial, "kyc"),
                !cuenta.isBlank());
    }
}
