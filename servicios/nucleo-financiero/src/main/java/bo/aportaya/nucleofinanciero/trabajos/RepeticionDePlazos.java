package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.PlazosDePersonas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Repite a diario {@code nucleo_financiero.plazo_de_persona} (ver {@link PlazosDePersonas}), de a tandas. Dos replicas a la vez
 * solo repiten de mas: quien escucha descarta lo que no es mas nuevo.
 */
@Component
public class RepeticionDePlazos {

    private static final Logger LOG = LoggerFactory.getLogger(RepeticionDePlazos.class);
    private static final int POR_TANDA = 200;

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e7");

    private final PlazosDePersonas plazos;

    public RepeticionDePlazos(PlazosDePersonas plazos) {
        this.plazos = plazos;
    }

    @Scheduled(cron = "${aportaya.plazos.repeticion.cron:0 40 3 * * *}", zone = "America/La_Paz")
    public void correr() {
        var sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            Optional<UUID> ultima = Optional.empty();
            do {
                ultima = plazos.repetir(ultima, POR_TANDA, sistema);
            } while (ultima.isPresent());
        } catch (RuntimeException fallo) {
            // La proxima corrida empieza de nuevo. Sin decir de quien era.
            LOG.error(
                    "repeticion de plazos · la corrida fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
