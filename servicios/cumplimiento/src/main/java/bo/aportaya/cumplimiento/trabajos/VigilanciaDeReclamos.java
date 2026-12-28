package bo.aportaya.cumplimiento.trabajos;

import bo.aportaya.cumplimiento.aplicacion.EscalarTareasVencidas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** El disparador de {@link EscalarTareasVencidas}. No decide nada: arma el contexto, llama y deja las dos cuentas a la vista. */
@Component
public class VigilanciaDeReclamos {

    public static final String TAREAS_VENCIDAS = "cumplimiento.tareas_de_reclamo_vencidas";
    public static final String RECLAMOS_POR_VENCER = "cumplimiento.reclamos_por_vencer";

    private static final Logger LOG = LoggerFactory.getLogger(VigilanciaDeReclamos.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000152");

    private final EscalarTareasVencidas escalar;
    private final AtomicInteger vencidas = new AtomicInteger();
    private final AtomicInteger porVencer = new AtomicInteger();

    public VigilanciaDeReclamos(EscalarTareasVencidas escalar, MeterRegistry metricas) {
        this.escalar = escalar;
        Gauge.builder(TAREAS_VENCIDAS, vencidas, AtomicInteger::get)
                .description("Tareas de reclamos vencidas y sin resolver")
                .register(metricas);
        Gauge.builder(RECLAMOS_POR_VENCER, porVencer, AtomicInteger::get)
                .description("Reclamos sin contestar a los que les queda poco plazo")
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.reclamos.cron-de-vigilancia}", zone = "America/La_Paz")
    public void correr() {
        try {
            var cuentas = escalar.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            vencidas.set(cuentas.tareasVencidas());
            porVencer.set(cuentas.reclamosPorVencer());
            if (cuentas.tareasVencidas() + cuentas.reclamosPorVencer() > 0) {
                LOG.warn(
                        "CU-52 · {} tarea(s) de reclamo vencidas y {} reclamo(s) por vencer sin contestar",
                        cuentas.tareasVencidas(),
                        cuentas.reclamosPorVencer());
            }
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "CU-52 · no se pudieron revisar los reclamos: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
