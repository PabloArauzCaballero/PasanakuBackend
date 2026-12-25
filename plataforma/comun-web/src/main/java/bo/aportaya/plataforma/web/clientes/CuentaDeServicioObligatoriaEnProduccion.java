package bo.aportaya.plataforma.web.clientes;

import java.util.Arrays;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * En {@code production} y {@code staging} la cuenta de servicio es obligatoria SIEMPRE: esta propiedad gana a la variable
 * {@code EXIGIR_CUENTA_DE_SERVICIO}, que solo sirve para una emergencia en TEST. Va aca y no en cada application.yml para
 * que un servicio nuevo no se la pueda olvidar.
 */
public class CuentaDeServicioObligatoriaEnProduccion implements EnvironmentPostProcessor {

    static final String PROPIEDAD = "aportaya.servicios.credencial-obligatoria";
    static final String FUENTE = "aportaya-cuenta-de-servicio-obligatoria";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment entorno, SpringApplication aplicacion) {
        boolean productivo = Arrays.stream(entorno.getActiveProfiles())
                .anyMatch(perfil -> "production".equalsIgnoreCase(perfil) || "staging".equalsIgnoreCase(perfil));
        if (productivo) {
            entorno.getPropertySources().addFirst(new MapPropertySource(FUENTE, Map.of(PROPIEDAD, "true")));
        }
    }
}
