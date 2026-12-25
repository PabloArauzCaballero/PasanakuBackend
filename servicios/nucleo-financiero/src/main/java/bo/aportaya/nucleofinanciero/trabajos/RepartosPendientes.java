package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.CU215RepartirAlCierre;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-215 · vuelve sobre los grupos terminados que esperan algo: un asiento, plata, una billetera, o una cuota que se debito tarde. Dos replicas a la vez no
 * pagan dos veces: la billetera del grupo se toma primero.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class RepartosPendientes {

    private static final Logger LOG = LoggerFactory.getLogger(RepartosPendientes.class);
    private static final int TANDA = 50;

    private final CU215RepartirAlCierre repartos;

    public RepartosPendientes(CU215RepartirAlCierre repartos) {
        this.repartos = repartos;
    }

    @Scheduled(cron = "${aportaya.reparto-del-cierre.cron:0 5/10 * * * *}", zone = "America/La_Paz")
    public void correr() {
        UUID desde = new UUID(0L, 0L);
        List<UUID> grupos;
        while (!(grupos = repartos.porMirar(desde, TANDA, traza())).isEmpty()) {
            for (UUID grupo : grupos) {
                desde = grupo;
                try {
                    int pagados = repartos.revisar(grupo, traza()).pagados();
                    if (pagados > 0) {
                        LOG.info("CU-215 · grupo {}: {} pago(s) que esperaban", grupo, pagados);
                    }
                } catch (RuntimeException fallo) {
                    // Un grupo con problemas no frena a los demas; la vuelta siguiente lo retoma.
                    LOG.warn(
                            "CU-215 · grupo {}: no se pudo repartir ({})",
                            grupo,
                            fallo.getClass().getSimpleName());
                }
            }
        }
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }
}
