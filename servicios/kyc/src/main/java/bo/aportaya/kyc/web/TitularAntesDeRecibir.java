package bo.aportaya.kyc.web;

import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * La foto del expediente se recibe solo si quien la manda es su titular (condicion 127). El control es el mismo de
 * siempre, {@link TitularDelExpediente}, y el controlador lo repite: aca corre antes de recibir el archivo.
 */
@Configuration
public class TitularAntesDeRecibir implements WebMvcConfigurer, HandlerInterceptor {

    private static final String CABECERA = "Token-De-Alta";

    private final ObjectProvider<TokenDeAltaFirmado> tokenDeAlta;
    private final ObjectProvider<SesionDeLaPeticion> sesion;

    public TitularAntesDeRecibir(
            ObjectProvider<TokenDeAltaFirmado> tokenDeAlta, ObjectProvider<SesionDeLaPeticion> sesion) {
        this.tokenDeAlta = tokenDeAlta;
        this.sesion = sesion;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(this).addPathPatterns("/usuarios/{usuarioId}/documentos");
    }

    @Override
    public boolean preHandle(HttpServletRequest peticion, HttpServletResponse respuesta, Object manejador) {
        // Sin Idempotency-Key el controlador contesta su 400 antes de pedir el archivo: ese orden no cambia.
        if (!"POST".equals(peticion.getMethod())
                || peticion.getHeader("Idempotency-Key") == null
                || !(peticion.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE)
                        instanceof Map<?, ?> variables)) {
            return true;
        }
        UUID usuarioId;
        try {
            usuarioId = UUID.fromString(String.valueOf(variables.get("usuarioId")));
        } catch (IllegalArgumentException malFormado) {
            return true; // lo rechaza Spring al armar los argumentos, con su 400 de siempre
        }
        new TitularDelExpediente(tokenDeAlta.getObject(), sesion.getObject())
                .exigir(usuarioId, peticion.getHeader(CABECERA));
        return true;
    }
}
