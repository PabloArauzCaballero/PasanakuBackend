package bo.aportaya.plataforma.mensajeria;

import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * N1 (ADR-051) · lo que un servicio nuevo hereda sin escribirlo, con la precedencia mas baja: sin hilos virtuales,
 * el planificador con varios hilos y el HTTP acotado (cada hilo de plataforma cuesta memoria y el contenedor tiene
 * 512 MB).
 */
public final class DefaultsDeHilos implements EnvironmentPostProcessor {

    static final String FUENTE = "aportaya-hilos";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment entorno, SpringApplication aplicacion) {
        if (!entorno.getPropertySources().contains(FUENTE)) {
            entorno.getPropertySources()
                    .addLast(new MapPropertySource(
                            FUENTE,
                            Map.of(
                                    "spring.threads.virtual.enabled", "false",
                                    "spring.task.scheduling.pool.size", "4",
                                    "server.tomcat.threads.max", "50",
                                    // El sondeo crea un AdminClient y este vuelca toda su configuracion en INFO.
                                    "logging.level.org.apache.kafka.clients.admin.AdminClientConfig", "warn")));
        }
    }
}
