package bo.aportaya.inversiones.trabajos;

import bo.aportaya.inversiones.aplicacion.CU122ConsultarOrdenes;
import bo.aportaya.inversiones.aplicacion.OperacionesProgramables;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada minuto pregunta al aliado por las ordenes sin respuesta a las que ya les toca. <b>No decide nada</b>: la espera, el
 * tope y que hacer con lo que conteste son de {@link CU122ConsultarOrdenes}. Si dos replicas corrieran a la vez, cada orden
 * la toma una sola.
 */
@Component
@ConditionalOnProperty(name = "aportaya.inversiones.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class ConsultaDeOrdenes {

    private static final Logger LOG = LoggerFactory.getLogger(ConsultaDeOrdenes.class);

    private final CU122ConsultarOrdenes consulta;
    private final OperacionesProgramables operaciones;

    public ConsultaDeOrdenes(CU122ConsultarOrdenes consulta, OperacionesProgramables operaciones) {
        this.consulta = consulta;
        this.operaciones = operaciones;
    }

    @Scheduled(cron = "${aportaya.inversiones.trabajos.consulta-de-ordenes.cron:30 * * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "inversiones.consulta-de-ordenes", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void correr() {
        try {
            int hechas = consulta.consultar(operaciones.sistema());
            if (hechas > 0) {
                LOG.info("inversiones · se consulto al aliado por {} orden(es) sin respuesta", hechas);
            }
        } catch (RuntimeException fallo) {
            // Una vuelta fallida no tumba el planificador: se vuelve a preguntar en la proxima.
            LOG.warn(
                    "inversiones · la consulta de ordenes fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
