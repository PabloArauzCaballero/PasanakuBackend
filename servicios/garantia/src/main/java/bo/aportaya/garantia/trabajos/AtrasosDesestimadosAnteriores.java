package bo.aportaya.garantia.trabajos;

import bo.aportaya.garantia.aplicacion.AvisarAtrasosDesestimados;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** El disparador de {@link AvisarAtrasosDesestimados}. Despues de la primera vuelta no encuentra nada que avisar. */
@Component
public class AtrasosDesestimadosAnteriores {

    private static final Logger LOG = LoggerFactory.getLogger(AtrasosDesestimadosAnteriores.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-0000000000fa");

    private final AvisarAtrasosDesestimados avisar;

    public AtrasosDesestimadosAnteriores(AvisarAtrasosDesestimados avisar) {
        this.avisar = avisar;
    }

    @Scheduled(cron = "${aportaya.incumplimiento.atrasos-desestimados.cron:0 */10 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-atrasos-desestimados", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int avisados = avisar.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            if (avisados > 0) {
                LOG.info("{} atraso(s) desestimados antes de existir el aviso, publicados", avisados);
            }
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "avisar los atrasos desestimados fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
