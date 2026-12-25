package bo.aportaya.garantia.trabajos;

import bo.aportaya.garantia.aplicacion.AvisarPlazosDelExpediente;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** El disparador de {@link AvisarPlazosDelExpediente}, cada hora y de dia. Lo que impide dos avisos es la marca, no el lock. */
@Component
@ConditionalOnProperty(name = "aportaya.incumplimiento.avisos-de-plazo.habilitado", havingValue = "true")
public class PlazosDelExpediente {

    private static final Logger LOG = LoggerFactory.getLogger(PlazosDelExpediente.class);

    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000066");

    private final AvisarPlazosDelExpediente avisar;

    public PlazosDelExpediente(AvisarPlazosDelExpediente avisar) {
        this.avisar = avisar;
    }

    @Scheduled(cron = "${aportaya.incumplimiento.avisos-de-plazo.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-plazos-del-expediente", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var avisados = avisar.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            LOG.info("expedientes: {} por vencer, {} firmes", avisados.porVencer(), avisados.firmes());
        } catch (RuntimeException fallo) {
            // La hora siguiente retoma: sin la marca, el expediente sigue pendiente.
            LOG.warn("los avisos de plazo fallaron: {}", fallo.getClass().getSimpleName());
        }
    }
}
