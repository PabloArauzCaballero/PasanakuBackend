package bo.aportaya.cumplimiento.trabajos;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPendientes;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas.ListasNoDisponibles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** El disparador de {@link CribarPendientes}. No decide nada; correr en dos replicas a la vez no duplica cribados. */
@Component
@ConditionalOnProperty(name = "cumplimiento.cribado.recorrido.habilitado", havingValue = "true", matchIfMissing = true)
public class RecorridoDeListas {

    private static final Logger LOG = LoggerFactory.getLogger(RecorridoDeListas.class);

    private final CribarPendientes pendientes;

    public RecorridoDeListas(CribarPendientes pendientes) {
        this.pendientes = pendientes;
    }

    @Scheduled(
            initialDelayString = "${cumplimiento.cribado.recorrido.cada}",
            fixedDelayString = "${cumplimiento.cribado.recorrido.cada}")
    public void correr() {
        try {
            int hechos = pendientes.beneficiarios();
            if (hechos > 0) {
                LOG.info("recorrido de listas: {} cribados", hechos);
            }
        } catch (ListasNoDisponibles caidas) {
            LOG.warn("recorrido de listas: las listas no estan disponibles; se reintenta");
        }
    }
}
