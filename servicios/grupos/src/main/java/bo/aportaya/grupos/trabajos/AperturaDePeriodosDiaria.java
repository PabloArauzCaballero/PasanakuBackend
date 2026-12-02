package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.AperturaDePeriodos;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * El disparador diario de {@link AperturaDePeriodos} (B-15). <b>No decide nada</b>: arma la traza y llama al caso de uso.
 *
 * <p><b>El lock ahorra trabajo, no da la correccion.</b> Lo que impide abrir dos veces un periodo es la precondicion del
 * {@code UPDATE} ({@code estado = 'PROGRAMADO'}): una segunda replica, o un segundo disparo del mismo dia, no abre nada.
 * Corre poco despues de medianoche en Bolivia, que es cuando cambia la fecha contra la que se compara.
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class AperturaDePeriodosDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(AperturaDePeriodosDiaria.class);

    private final AperturaDePeriodos apertura;

    public AperturaDePeriodosDiaria(AperturaDePeriodos apertura) {
        this.apertura = apertura;
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.apertura-periodos.cron:0 5 0 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-apertura-periodos", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var abiertos = apertura.abrirLosDeHoy(new Traza(UUID.randomUUID().toString()));
            // Solo ids, nunca montos ni personas (regla 90.2.1).
            abiertos.forEach(id -> LOG.info("B-15 · periodo {} ABIERTO", id));
        } catch (RuntimeException fallo) {
            // La vuelta siguiente retoma: lo que no se abrio sigue PROGRAMADO con su fecha cumplida.
            LOG.warn(
                    "B-15 · la apertura de periodos fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
