package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.MoraPorVencimiento;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * R19-01 · el disparador diario de P-16: el dia siguiente al fin de la gracia, la cuota impaga pasa a {@code EN_MORA}
 * aunque no se abra ningun periodo mas. <b>No decide nada</b>: arma el contexto de sistema y llama a
 * {@link MoraPorVencimiento#correr}.
 *
 * <p>Corre antes que los recargos (01:15 contra 01:30) para que el recargo del dia encuentre la cuota ya en mora; el orden
 * no cambia el resultado. <b>El lock ahorra trabajo, no da la correccion</b>: lo que impide dos transiciones es la
 * precondicion en el {@code UPDATE} (otra replica o un segundo disparo no encuentra nada que cambiar).
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class MoraPorVencimientoDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(MoraPorVencimientoDiaria.class);

    /** Identifica al proceso en la bitacora. Es el mismo siempre: es el mismo control. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000016");

    private final MoraPorVencimiento mora;

    public MoraPorVencimientoDiaria(MoraPorVencimiento mora) {
        this.mora = mora;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.mora.cron:0 15 1 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-mora-por-vencimiento", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int enMora = mora.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            if (enMora > 0) {
                // Solo el conteo: nunca montos ni personas (regla 90.2.1).
                LOG.info("P-16 · {} cuota(s) vencida(s) pasaron a EN_MORA", enMora);
            }
        } catch (RuntimeException fallo) {
            // El dia siguiente retoma: una cuota vencida e impaga sigue cumpliendo la precondicion.
            LOG.warn("P-16 · el vencimiento diario fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
