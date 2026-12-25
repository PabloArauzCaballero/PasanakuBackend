package bo.aportaya.entregas.trabajos;

import bo.aportaya.entregas.aplicacion.CompletarTurnosEntregados;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Dispara {@link CompletarTurnosEntregados}. <b>Apagado por omision</b>: al encenderlo, los grupos que ya entregaron todos sus
 * turnos TERMINAN, y eso dispara lo que escucha {@code grupos.ciclo_cerrado}. Se enciende despues de mirar la consulta de
 * grupos afectados, y se vuelve a apagar cuando informa cero.
 */
@Component
@ConditionalOnProperty(name = "aportaya.entregas.completar-turnos.habilitado", havingValue = "true")
public class CompletadoDeTurnosEntregados {

    private static final Logger BITACORA = LoggerFactory.getLogger(CompletadoDeTurnosEntregados.class);

    private final CompletarTurnosEntregados completar;
    private final int tanda;

    public CompletadoDeTurnosEntregados(
            CompletarTurnosEntregados completar, @Value("${aportaya.entregas.completar-turnos.tanda}") int tanda) {
        this.completar = completar;
        this.tanda = tanda;
    }

    @Scheduled(fixedDelayString = "${aportaya.entregas.completar-turnos.intervalo}")
    @SchedulerLock(name = "entregas.completar-turnos", lockAtMostFor = "PT5M")
    public void correr() {
        int avisados = completar.completar(tanda, new Traza(UUID.randomUUID().toString()));
        BITACORA.info("turnos entregados sin aviso completados en esta vuelta: {}", avisados);
    }
}
