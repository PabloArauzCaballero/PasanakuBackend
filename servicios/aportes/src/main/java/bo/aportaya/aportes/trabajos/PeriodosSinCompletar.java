package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.AvisarPeriodosSinCompletar;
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
 * El disparador de {@link AvisarPeriodosSinCompletar}: cada hora y solo de dia, para que el aviso no despierte a nadie y un
 * pago que estaba en camino se vuelva a mirar pronto. <b>El lock ahorra trabajo, no da la correccion</b>: lo que impide dos
 * avisos es la marca del periodo.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class PeriodosSinCompletar {

    private static final Logger LOG = LoggerFactory.getLogger(PeriodosSinCompletar.class);

    /** Identifica al proceso en la traza. Es el mismo siempre: es el mismo control. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000062");

    private final AvisarPeriodosSinCompletar avisar;

    public PeriodosSinCompletar(AvisarPeriodosSinCompletar avisar) {
        this.avisar = avisar;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.periodos-sin-completar.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-periodos-sin-completar", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            int avisados = avisar.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            if (avisados > 0) {
                LOG.info("{} periodo(s) vencidos sin completar", avisados);
            }
        } catch (RuntimeException fallo) {
            // La hora siguiente retoma: sin la marca, el periodo sigue en la lista.
            LOG.warn(
                    "el aviso de periodos sin completar fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
