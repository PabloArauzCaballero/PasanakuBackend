package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · el disparador diario del pago automatico (06:00 de La Paz, antes de que la gente empiece a pagar a mano). No decide
 * nada: llama a {@link PagoAutomaticoAlVencer#correr()}. El lock ahorra trabajo; lo que impide el doble cobro es la clave
 * {@code auto:<fecha>} y la precondicion del cobro.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class PagoAutomaticoDiario {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoDiario.class);

    private final PagoAutomaticoAlVencer pago;

    public PagoAutomaticoDiario(PagoAutomaticoAlVencer pago) {
        this.pago = pago;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.pago-automatico.cron:0 0 6 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-pago-automatico", lockAtMostFor = "PT30M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var r = pago.correr();
            if (r.intentadas() > 0) {
                // Solo conteos: nunca montos ni personas (regla 90.2.1).
                LOG.info(
                        "pago automatico: {} cuota(s) intentada(s), {} pagada(s), {} con fallo",
                        r.intentadas(),
                        r.pagadas(),
                        r.fallidas());
            }
        } catch (RuntimeException fallo) {
            // El dia siguiente retoma: la cuota sigue dentro de la gracia.
            LOG.warn(
                    "pago automatico: la corrida diaria fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
