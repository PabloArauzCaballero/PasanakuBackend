package bo.aportaya.garantia.trabajos;

import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** R-GAR-24 · retoma los avisos de mora que no se pudieron resolver al llegar. Lo que impide abrir dos es la fila, no el lock. */
@Component
@ConditionalOnProperty(name = "aportaya.garantia.expediente-automatico.habilitado", havingValue = "true")
public class AvisosDeMoraPorRetomar {

    private static final Logger LOG = LoggerFactory.getLogger(AvisosDeMoraPorRetomar.class);

    private final ExpedientePorCuotaEnMora expedientes;
    private final int tanda;

    public AvisosDeMoraPorRetomar(
            ExpedientePorCuotaEnMora expedientes,
            @Value("${aportaya.garantia.expediente-automatico.tanda}") int tanda) {
        if (tanda < 1) {
            throw new IllegalStateException("expediente-automatico.tanda: desde 1");
        }
        this.expedientes = expedientes;
        this.tanda = tanda;
    }

    @Scheduled(cron = "${aportaya.garantia.expediente-automatico.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-avisos-de-mora", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void correr() {
        try {
            int intentados = expedientes.retomar(tanda);
            if (intentados > 0) {
                LOG.info("avisos de mora retomados: {}", intentados);
            }
        } catch (RuntimeException fallo) {
            LOG.warn("retomar los avisos de mora fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
