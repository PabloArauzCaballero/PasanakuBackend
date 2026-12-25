package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.DespacharRetiros;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-11 · la corrida periodica de {@link DespacharRetiros}. Dos replicas a la vez no duplican: ver esa clase. */
@Component
public class DespachoDeRetiros {

    private static final Logger LOG = LoggerFactory.getLogger(DespachoDeRetiros.class);

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000013");

    private final DespacharRetiros despacho;

    public DespachoDeRetiros(DespacharRetiros despacho) {
        this.despacho = despacho;
    }

    @Scheduled(cron = "${aportaya.retiro.despacho.cron:*/30 * * * * *}", zone = "America/La_Paz")
    public void correr() {
        try {
            var corrida = despacho.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            if (corrida.resueltas() > 0 || corrida.fallidas() > 0) {
                LOG.info(
                        "CU-11 despacho · {} resuelta(s), {} en proceso, {} con fallo",
                        corrida.resueltas(),
                        corrida.enProceso(),
                        corrida.fallidas());
            }
        } catch (RuntimeException fallo) {
            // Un fallo no tumba el planificador: la proxima corrida lo reintenta.
            LOG.error("CU-11 despacho · la corrida fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
