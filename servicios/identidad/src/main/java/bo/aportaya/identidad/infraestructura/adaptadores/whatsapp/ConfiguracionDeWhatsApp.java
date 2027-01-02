package bo.aportaya.identidad.infraestructura.adaptadores.whatsapp;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** El interruptor del codigo por WhatsApp: apagado salvo que se pida, y encendido a medias no arranca (regla 90.3.4). */
@Configuration
public class ConfiguracionDeWhatsApp {

    @Bean
    public CodigoPorWhatsApp codigoPorWhatsApp(
            @Value("${aportaya.identidad.whatsapp.habilitado:false}") boolean habilitado,
            @Value("${aportaya.identidad.whatsapp.url:}") String url,
            @Value("${aportaya.identidad.whatsapp.clave:}") String clave,
            @Value("${aportaya.identidad.whatsapp.espera:PT10S}") Duration espera,
            ConfiguracionDeCircuito circuito) {
        if (!habilitado) {
            return new WhatsAppApagadoAdaptador();
        }
        if (url.isBlank() || clave.isBlank()) {
            throw new IllegalStateException(
                    "IDENTIDAD_WHATSAPP_HABILITADO=true exige IDENTIDAD_WHATSAPP_URL y IDENTIDAD_WHATSAPP_CLAVE");
        }
        var destino = URI.create(url.strip());
        if (destino.getHost() == null || !("http".equals(destino.getScheme()) || "https".equals(destino.getScheme()))) {
            throw new IllegalStateException("IDENTIDAD_WHATSAPP_URL no es una direccion http valida");
        }
        if (espera.isNegative() || espera.isZero()) {
            throw new IllegalStateException("aportaya.identidad.whatsapp.espera tiene que ser mayor que cero");
        }
        return new OpenWaOtpAdaptador(url.strip(), clave.strip(), espera, circuito);
    }
}
