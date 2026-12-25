package bo.aportaya.plataforma.web.clientes;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Fuera de {@code local} y {@code test} la cuenta de servicio es obligatoria SIEMPRE: esta propiedad gana a la variable
 * {@code EXIGIR_CUENTA_DE_SERVICIO}, que solo sirve para una emergencia en TEST. Lista blanca y no negra: un perfil mal
 * escrito («prod») se comporta como produccion. Va aca y no en cada application.yml para que un servicio nuevo no se la
 * pueda olvidar.
 */
public class CuentaDeServicioObligatoriaEnProduccion implements EnvironmentPostProcessor {

    static final String PROPIEDAD = "aportaya.servicios.credencial-obligatoria";
    private static final Set<String> DE_PRUEBA = Set.of("local", "test");
    static final String FUENTE = "aportaya-cuenta-de-servicio-obligatoria";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment entorno, SpringApplication aplicacion) {
        if (!esDePrueba(entorno)) {
            entorno.getPropertySources().addFirst(new MapPropertySource(FUENTE, Map.of(PROPIEDAD, "true")));
        }
    }

    /** Sin ningun perfil es una prueba unitaria, salvo que alguien haya cargado la variable: eso ya es un despliegue. */
    private static boolean esDePrueba(ConfigurableEnvironment entorno) {
        String[] perfiles = entorno.getActiveProfiles();
        if (perfiles.length == 0) {
            return !entorno.containsProperty("EXIGIR_CUENTA_DE_SERVICIO");
        }
        return Arrays.stream(perfiles).allMatch(perfil -> DE_PRUEBA.contains(perfil.toLowerCase(Locale.ROOT)));
    }
}
