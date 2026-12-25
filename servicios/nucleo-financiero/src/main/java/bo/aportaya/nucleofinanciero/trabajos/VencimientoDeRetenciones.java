package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetencionesVencidas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-13 5a (condicion 250) · la corrida periodica de {@link LiberarRetencionesVencidas}. Que esto corra lo prueba {@code
 * CU13VencenSolasTest} sin llamarlo: el metodo ya existia y nadie lo ejecutaba.
 */
@Component
public class VencimientoDeRetenciones {

    private static final Logger LOG = LoggerFactory.getLogger(VencimientoDeRetenciones.class);

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000014");

    private final LiberarRetencionesVencidas vencidas;
    private final AtomicLong sinLiberar = new AtomicLong();
    private final AtomicLong porMirar = new AtomicLong();
    private final AtomicLong ultimaCorrida = new AtomicLong();

    public VencimientoDeRetenciones(LiberarRetencionesVencidas vencidas, MeterRegistry metricas) {
        this.vencidas = vencidas;
        Gauge.builder("retenciones_vencidas_sin_liberar", sinLiberar, AtomicLong::get)
                .description("Vencidas hace mas de 10 minutos que ya debian haber vuelto a su dueno")
                .register(metricas);
        Gauge.builder("retenciones_vencidas_por_mirar", porMirar, AtomicLong::get)
                .description("Vencidas que no se sueltan solas: las decide una persona")
                .register(metricas);
        Gauge.builder("retenciones_vencidas_ultima_corrida", ultimaCorrida, AtomicLong::get)
                .description("Hora de la ultima corrida completa, en segundos desde 1970; 0 si todavia no hubo")
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.retencion.vencimiento.cron:40 * * * * *}", zone = "America/La_Paz")
    public void correr() {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            var corrida = vencidas.correr(sistema);
            var atrasadas = vencidas.atrasadas(sistema);
            sinLiberar.set(atrasadas.sinLiberar());
            porMirar.set(atrasadas.porMirar());
            ultimaCorrida.set(Instant.now().getEpochSecond());
            if (corrida.liberadas() > 0 || corrida.fallidas() > 0) {
                LOG.info(
                        "CU-13 vencimiento · {} liberada(s), {} con fallo, {} atrasada(s)",
                        corrida.liberadas(),
                        corrida.fallidas(),
                        atrasadas.sinLiberar());
            }
        } catch (RuntimeException fallo) {
            // Un fallo no tumba el planificador: la proxima corrida lo reintenta.
            LOG.error(
                    "CU-13 vencimiento · la corrida fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
