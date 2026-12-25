package bo.aportaya.publicidad.trabajos;

import bo.aportaya.publicidad.socios.aplicacion.DifundirMiembros;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-145 · corre {@link DifundirMiembros} cada pocos segundos: ADR-070 tolera 60 s de desfase en el chat. */
@Component
public class DifusionDeMiembros {

    private static final Logger BITACORA = LoggerFactory.getLogger(DifusionDeMiembros.class);
    private static final int POR_CORRIDA = 200;

    private final DifundirMiembros difundir;

    public DifusionDeMiembros(DifundirMiembros difundir) {
        this.difundir = difundir;
    }

    @Scheduled(fixedDelayString = "${aportaya.socios.difusion-de-miembros-intervalo}")
    @SchedulerLock(name = "publicidad.difusion-de-miembros", lockAtMostFor = "PT2M")
    public void correr() {
        int avisados = difundir.correr(POR_CORRIDA);
        if (avisados > 0) {
            BITACORA.info("cambios de miembros de negocios avisados: {}", avisados);
        }
    }
}
