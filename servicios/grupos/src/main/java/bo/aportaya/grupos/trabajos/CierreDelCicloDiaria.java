package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.CierreDelCicloDelGrupo;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S7.M3 · el disparador de {@link CierreDelCicloDelGrupo}. No decide nada: arma la traza, llama al caso de uso y deja
 * constancia. La correccion no la da el lock sino la precondicion del {@code UPDATE}; si una vuelta falla, la siguiente
 * retoma (el grupo sigue en curso con su ultimo periodo cerrado). Solo ids y conteos (regla 90.2.1).
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class CierreDelCicloDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(CierreDelCicloDiaria.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.cierre_de_ciclo";

    private final CierreDelCicloDelGrupo cierre;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter cerrados;
    private final AtomicLong ultimoExito = new AtomicLong();

    public CierreDelCicloDiaria(CierreDelCicloDelGrupo cierre, Reloj reloj, MeterRegistry metricas) {
        this.cierre = cierre;
        this.reloj = reloj;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.cerrados = Counter.builder(METRICA + ".cerrados")
                .description("Grupos cuyo ciclo cerro (pasaron a FINALIZADO)")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.cierre-de-ciclo.cron:0 15 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-cierre-de-ciclo", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var hoy = cierre.cerrarLosTerminados(new Traza(traza));
            hoy.forEach(id -> LOG.info("H3.S7.M3 · ciclo del grupo {} CERRADO", id));
            cerrados.increment(hoy.size());
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info("H3.S7.M3 · vuelta de cierre de ciclo OK: {} cerrado(s)", hoy.size());
        } catch (RuntimeException fallo) {
            vueltasError.increment();
            LOG.warn(
                    "H3.S7.M3 · la vuelta de cierre de ciclo fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
