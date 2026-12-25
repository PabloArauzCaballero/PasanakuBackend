package bo.aportaya.plataforma.archivos;

import java.util.Arrays;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Pone {@link CuentaDelAlmacen} en todo servicio que declare el almacen, salvo con perfil {@code local} o {@code test}, donde
 * se usa la cuenta de desarrollo. Lista blanca: un perfil mal escrito, o ninguno, se comporta como produccion.
 */
@AutoConfiguration
@Conditional(ConfiguracionDeLaCuentaDelAlmacen.ConAlmacenFueraDePrueba.class)
public class ConfiguracionDeLaCuentaDelAlmacen {

    @Bean
    public CuentaDelAlmacen cuentaDelAlmacen(
            @Value("${aportaya.archivos.url}") String url,
            @Value("${aportaya.archivos.usuario:}") String usuario,
            @Value("${aportaya.archivos.clave:}") String clave,
            @Value("${aportaya.archivos.bucket}") String bucket,
            @Value("${aportaya.archivos.carpeta:}") String[] carpetas) {
        return new CuentaDelAlmacen(url, usuario, clave, bucket, carpetas);
    }

    static class ConAlmacenFueraDePrueba extends SpringBootCondition {
        private static final Set<String> DE_PRUEBA = Set.of("local", "test");

        @Override
        public ConditionOutcome getMatchOutcome(ConditionContext contexto, AnnotatedTypeMetadata metadatos) {
            String[] perfiles = contexto.getEnvironment().getActiveProfiles();
            boolean dePrueba = perfiles.length > 0 && Arrays.stream(perfiles).allMatch(DE_PRUEBA::contains);
            // Direccion vacia: publicidad arranca sin almacen y responde 503 (AlmacenDelSocioPorMinio).
            boolean hayAlmacen = !contexto.getEnvironment()
                    .getProperty("aportaya.archivos.url", "")
                    .isBlank();
            return new ConditionOutcome(
                    hayAlmacen && !dePrueba,
                    ConditionMessage.of("almacen " + hayAlmacen + ", perfiles " + Arrays.toString(perfiles)));
        }
    }
}
