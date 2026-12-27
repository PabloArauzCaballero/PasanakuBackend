package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.VigilarAlarmas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada minuto mira si el evaluador de alarmas sigue vivo. Corre en todas las réplicas, sin candado: el aviso es único por su
 * clave. Apagado donde no hay evaluador (desarrollo); el compose lo enciende.
 */
@Component
@ConditionalOnProperty("aportaya.alarmas.vigia-habilitado")
public class VigiaDeAlarmas {

    private static final Logger LOG = LoggerFactory.getLogger(VigiaDeAlarmas.class);

    private final VigilarAlarmas vigilar;

    public VigiaDeAlarmas(VigilarAlarmas vigilar) {
        this.vigilar = vigilar;
    }

    @Scheduled(fixedDelayString = "PT1M")
    public void correr() {
        try {
            vigilar.vigilar(ContextoSesion.deSistema(
                    UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
        } catch (RuntimeException fallo) {
            LOG.warn("No se pudo mirar si las alarmas siguen vivas en esta vuelta", fallo);
        }
    }
}
