package bo.aportaya.garantia.trabajos;

import bo.aportaya.garantia.aplicacion.CierreConReintento;
import bo.aportaya.garantia.aplicacion.CoberturaDeLasVencidas;
import bo.aportaya.garantia.aplicacion.SolvenciaPeriodicaDeLosFondos;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Las tareas periodicas del modelo A. Lo que impide cubrir o avisar dos veces son las filas, no este candado. */
@Component
@ConditionalOnProperty(name = "aportaya.modelo-a.habilitado", havingValue = "true")
public class TrabajosDelModeloA {

    private static final Logger LOG = LoggerFactory.getLogger(TrabajosDelModeloA.class);

    private final CoberturaDeLasVencidas cobertura;
    private final SolvenciaPeriodicaDeLosFondos solvencia;

    private final CierreConReintento cierre;

    public TrabajosDelModeloA(
            CoberturaDeLasVencidas cobertura, SolvenciaPeriodicaDeLosFondos solvencia, CierreConReintento cierre) {
        this.cierre = cierre;
        this.cobertura = cobertura;
        this.solvencia = solvencia;
    }

    @Scheduled(cron = "${aportaya.modelo-a.cobertura.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-cobertura-de-las-vencidas", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void cubrirLasVencidas() {
        LOG.info("cobertura de las vencidas: {}", cobertura.cubrirTodas());
    }

    @Scheduled(cron = "${aportaya.modelo-a.cierre.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-cierres-frenados", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void reintentarLosCierres() {
        LOG.info("cierres frenados reintentados, cerrados: {}", cierre.reintentarLosFrenados());
    }

    @Scheduled(cron = "${aportaya.modelo-a.solvencia.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "garantia-solvencia-de-los-fondos", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void evaluarLaSolvencia() {
        LOG.info("solvencia de los fondos: {}", solvencia.evaluarTodos(UUID.randomUUID()));
    }
}
