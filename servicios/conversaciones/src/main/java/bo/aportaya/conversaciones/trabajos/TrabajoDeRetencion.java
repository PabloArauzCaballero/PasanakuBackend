package bo.aportaya.conversaciones.trabajos;

import bo.aportaya.conversaciones.aplicacion.chat.RetencionDelChat;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-157 4 · la retencion del chat una vez por dia, con un solo ejecutor entre replicas (ShedLock, ADR-018). La logica
 * vive en {@link RetencionDelChat}: aca solo el horario y el candado.
 */
@Component
public class TrabajoDeRetencion {

    private final RetencionDelChat retencion;

    public TrabajoDeRetencion(RetencionDelChat retencion) {
        this.retencion = retencion;
    }

    @Scheduled(cron = "${aportaya.conversaciones.retencion.cron}", zone = "${aportaya.zona-horaria}")
    @SchedulerLock(name = "conversaciones.retencion", lockAtMostFor = "PT30M")
    public void retener() {
        retencion.correr();
    }
}
