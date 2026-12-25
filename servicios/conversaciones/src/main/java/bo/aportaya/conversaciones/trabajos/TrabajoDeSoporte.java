package bo.aportaya.conversaciones.trabajos;

import bo.aportaya.conversaciones.aplicacion.soporte.MantenimientoDeSoporte;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-161 · el mantenimiento de los tickets, con un solo ejecutor entre replicas (ShedLock, ADR-018). */
@Component
public class TrabajoDeSoporte {

    private final MantenimientoDeSoporte mantenimiento;

    public TrabajoDeSoporte(MantenimientoDeSoporte mantenimiento) {
        this.mantenimiento = mantenimiento;
    }

    @Scheduled(cron = "${aportaya.conversaciones.soporte-cron}", zone = "${aportaya.zona-horaria}")
    @SchedulerLock(name = "conversaciones.soporte", lockAtMostFor = "PT30M")
    public void mantener() {
        mantenimiento.cerrarResueltos();
        mantenimiento.darDeBajaAbandonados();
    }

    @Scheduled(cron = "${aportaya.conversaciones.soporte-vencidos-cron}", zone = "${aportaya.zona-horaria}")
    @SchedulerLock(name = "conversaciones.soporte-vencidos", lockAtMostFor = "PT4M")
    public void avisarVencidos() {
        mantenimiento.avisarVencidos();
    }
}
