package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.QuitarRecargoPorDescargo;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Los recargos improcedentes que esperaban un pago sin debitar: puede tardar lo que dure una caida, por eso no se reintenta. */
@Component
public class RecargosPorQuitar {

    private static final Logger LOG = LoggerFactory.getLogger(RecargosPorQuitar.class);
    private static final int TANDA = 200;

    private final QuitarRecargoPorDescargo recargos;

    public RecargosPorQuitar(QuitarRecargoPorDescargo recargos) {
        this.recargos = recargos;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.recargos-por-quitar.cron:0 */5 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-recargos-por-quitar", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int terminados = recargos.retomar(TANDA, new Traza(UUID.randomUUID().toString()));
            if (terminados > 0) {
                LOG.info("CU-25 · {} recargo(s) improcedentes terminados al resolverse su pago", terminados);
            }
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "CU-25 · la vuelta de recargos por quitar fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
