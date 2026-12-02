package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.ReconciliacionDeCuotas;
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
 * El disparador de {@link ReconciliacionDeCuotas} (R8-18). Cada hora, con ShedLock (ahorra trabajo; la correccion la dan el
 * consumidor idempotente y la relectura del estado en la base).
 *
 * <p>Visibilidad (regla 96.7.4): traza de la vuelta en el MDC ({@code trazaId}); un renglon por vuelta con los conteos (solo
 * conteos); medidores {@code aportaya.grupos.reconciliacion_cuotas.vueltas{resultado}}, {@code …reavisados},
 * {@code …sin_respuesta}, el gauge {@code …periodos_abiertos_sin_cuotas} (los que la ultima vuelta encontro sin cuotas: la
 * senal para alertar) y {@code …ultimo_exito_epoch_segundos}. R8-19: si `aportes` no contesto por algun periodo, o la vuelta
 * fallo, el resultado es {@code error} y el ultimo exito no se mueve.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.grupos.trabajos.reconciliacion-cuotas.habilitada",
        havingValue = "true",
        matchIfMissing = true)
public class ReconciliacionDeCuotasDePeriodos {

    private static final Logger LOG = LoggerFactory.getLogger(ReconciliacionDeCuotasDePeriodos.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.reconciliacion_cuotas";

    private final ReconciliacionDeCuotas reconciliacion;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter reavisados;
    private final Counter sinRespuesta;
    private final AtomicLong sinCuotas = new AtomicLong();
    private final AtomicLong ultimoExito = new AtomicLong();

    public ReconciliacionDeCuotasDePeriodos(
            ReconciliacionDeCuotas reconciliacion, Reloj reloj, MeterRegistry metricas) {
        this.reconciliacion = reconciliacion;
        this.reloj = reloj;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.reavisados = Counter.builder(METRICA + ".reavisados")
                .description("Periodos ABIERTO sin cuotas a los que se les volvio a publicar periodo_abierto")
                .register(metricas);
        this.sinRespuesta = Counter.builder(METRICA + ".sin_respuesta")
                .description("Periodos por los que aportes no contesto")
                .register(metricas);
        metricas.gauge(METRICA + ".periodos_abiertos_sin_cuotas", sinCuotas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.reconciliacion-cuotas.cron:0 50 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-reconciliacion-cuotas", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var v = reconciliacion.reconciliar(new Traza(traza));
            sinCuotas.set(v.sinCuotas());
            reavisados.increment(v.reavisados());
            sinRespuesta.increment(v.sinRespuesta());
            String renglon = "{} revisados, {} sin cuotas, {} re-avisados, {} sin respuesta de aportes";
            if (v.sinRespuesta() > 0) {
                vueltasError.increment();
                LOG.warn(
                        "R8-18 · reconciliacion de cuotas en ERROR: " + renglon,
                        v.revisados(),
                        v.sinCuotas(),
                        v.reavisados(),
                        v.sinRespuesta());
            } else {
                vueltasOk.increment();
                ultimoExito.set(reloj.ahora().getEpochSecond());
                LOG.info(
                        "R8-18 · reconciliacion de cuotas OK: " + renglon,
                        v.revisados(),
                        v.sinCuotas(),
                        v.reavisados(),
                        v.sinRespuesta());
            }
        } catch (RuntimeException fallo) {
            vueltasError.increment();
            LOG.warn(
                    "R8-18 · la reconciliacion de cuotas fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
