package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.AnularCuotasDelRetirado;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Las cuotas de quien se retiro que no se pudieron anular porque tenian un pago esperando el debito. Un pago puede esperar lo
 * que dure una caida de {@code nucleo-financiero}: mas que los reintentos del aviso, por eso no se depende de ellos.
 */
@Component
public class CuotasPorAnularDeRetirados {

    private static final Logger LOG = LoggerFactory.getLogger(CuotasPorAnularDeRetirados.class);
    private static final int TANDA = 200;

    private final AnularCuotasDelRetirado retirados;

    public CuotasPorAnularDeRetirados(AnularCuotasDelRetirado retirados) {
        this.retirados = retirados;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.cuotas-de-retirados.cron:0 */10 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-cuotas-de-retirados", lockAtMostFor = "PT5M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int anuladas = retirados.retomar(TANDA, new Traza(UUID.randomUUID().toString()));
            if (anuladas > 0) {
                LOG.info("CU-65 · {} cuota(s) de personas retiradas, anuladas al resolverse su pago", anuladas);
            }
        } catch (RuntimeException fallo) {
            // La vuelta siguiente las retoma: siguen anotadas y vivas.
            LOG.warn(
                    "CU-65 · la vuelta de cuotas de retirados fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
