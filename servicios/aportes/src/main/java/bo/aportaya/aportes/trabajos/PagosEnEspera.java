package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.AplicarPagosEnEspera;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada minuto: los pagos por QR que esperan que termine otro pago de la misma cuota ({@link AplicarPagosEnEspera}). */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class PagosEnEspera {

    private static final Logger LOG = LoggerFactory.getLogger(PagosEnEspera.class);
    private static final int TANDA = 100;

    private final AplicarPagosEnEspera aplicar;

    public PagosEnEspera(AplicarPagosEnEspera aplicar) {
        this.aplicar = aplicar;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.pagos-en-espera.cron:30 * * * * *}", zone = "America/La_Paz")
    public void correr() {
        for (var id : aplicar.enEspera(TANDA)) {
            try {
                aplicar.intentar(id);
            } catch (RuntimeException fallo) {
                LOG.warn(
                        "CU-173 · no se pudo aplicar {}: {}",
                        id,
                        fallo.getClass().getSimpleName());
            }
        }
    }
}
