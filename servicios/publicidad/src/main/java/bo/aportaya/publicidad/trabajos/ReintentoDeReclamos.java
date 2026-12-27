package bo.aportaya.publicidad.trabajos;

import bo.aportaya.publicidad.aplicacion.CU162ReclamoDeEntrega;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-162 · los reclamos que quedaron a medias con el nucleo caido. Un solo ejecutor entre replicas. */
@Component
public class ReintentoDeReclamos {

    private static final Logger BITACORA = LoggerFactory.getLogger(ReintentoDeReclamos.class);
    private static final int POR_CORRIDA = 50;

    private final CU162ReclamoDeEntrega reclamos;

    public ReintentoDeReclamos(CU162ReclamoDeEntrega reclamos) {
        this.reclamos = reclamos;
    }

    @Scheduled(fixedDelayString = "${aportaya.publicidad.entrega.reintento-intervalo}")
    @SchedulerLock(name = "publicidad.reintento-de-reclamos", lockAtMostFor = "PT10M")
    public void correr() {
        int hechas = reclamos.retomar(POR_CORRIDA);
        if (hechas > 0) {
            BITACORA.info("reclamos de entrega que avanzaron: {}", hechas);
        }
    }
}
