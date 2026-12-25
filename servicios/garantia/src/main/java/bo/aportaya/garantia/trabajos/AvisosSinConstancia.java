package bo.aportaya.garantia.trabajos;

import bo.aportaya.garantia.aplicacion.AvisarDeNuevo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** El disparador de {@link AvisarDeNuevo}, cada hora y de dia. Lo que impide dos avisos es la marca, no el lock. */
@Component
@ConditionalOnProperty(name = "aportaya.incumplimiento.avisar-de-nuevo.habilitado", havingValue = "true")
public class AvisosSinConstancia {

    private static final Logger LOG = LoggerFactory.getLogger(AvisosSinConstancia.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000f9");

    private final AvisarDeNuevo avisarDeNuevo;

    public AvisosSinConstancia(AvisarDeNuevo avisarDeNuevo) {
        this.avisarDeNuevo = avisarDeNuevo;
    }

    @Scheduled(cron = "${aportaya.incumplimiento.avisar-de-nuevo.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-avisos-sin-constancia", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var vuelta = avisarDeNuevo.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            LOG.info(
                    "expedientes sin constancia de aviso: {} avisados de nuevo, {} para revisar por una persona",
                    vuelta.avisados(),
                    vuelta.paraRevisar());
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "volver a avisar los expedientes fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
