package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.ReconciliacionDeCuotas;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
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
 * <p>Visibilidad (regla 96.7.4): traza de la vuelta en el MDC ({@code trazaId}); un renglon por vuelta con los conteos y la
 * duracion (solo conteos); medidores {@code aportaya.grupos.reconciliacion_cuotas.vueltas{resultado}}, {@code …consultas}
 * (llamadas a aportes: R8-21 las acota), {@code …reavisados}, {@code …confirmados}, {@code …sin_respuesta}, el temporizador
 * {@code …duracion} (el plazo de vuelta medido, R8-21), el gauge {@code …periodos_abiertos_incompletos} (los que la ultima
 * vuelta encontro con menos cuotas que cupos: la senal para alertar, R8-20) y {@code …ultimo_exito_epoch_segundos}. R8-19: si
 * `aportes` no contesto por algun periodo, o la vuelta fallo, el resultado es {@code error} y el ultimo exito no se mueve. Una
 * vuelta que el plazo corto es {@code cortada}: no es un fallo (lo confirmado no vuelve a preguntarse y el resto lo toma la
 * siguiente), pero tampoco es un barrido completo, asi que el ultimo exito tampoco se mueve.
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
    private final Counter vueltasCortadas;
    private final Counter consultas;
    private final Counter reavisados;
    private final Counter confirmados;
    private final Counter sinRespuesta;
    private final Timer duracion;
    private final AtomicLong incompletos = new AtomicLong();
    private final AtomicLong ultimoExito = new AtomicLong();

    public ReconciliacionDeCuotasDePeriodos(
            ReconciliacionDeCuotas reconciliacion, Reloj reloj, MeterRegistry metricas) {
        this.reconciliacion = reconciliacion;
        this.reloj = reloj;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.vueltasCortadas = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "cortada")
                .register(metricas);
        this.consultas = Counter.builder(METRICA + ".consultas")
                .description("Llamadas a aportes por el conteo de cuotas de un periodo")
                .register(metricas);
        this.reavisados = Counter.builder(METRICA + ".reavisados")
                .description("Periodos ABIERTO incompletos a los que se les volvio a publicar periodo_abierto")
                .register(metricas);
        this.confirmados = Counter.builder(METRICA + ".confirmados")
                .description("Periodos ABIERTO que quedaron confirmados con todas sus cuotas")
                .register(metricas);
        this.sinRespuesta = Counter.builder(METRICA + ".sin_respuesta")
                .description("Periodos por los que aportes no contesto")
                .register(metricas);
        this.duracion = Timer.builder(METRICA + ".duracion")
                .description("Lo que tardo cada vuelta de la reconciliacion de cuotas")
                .register(metricas);
        // Referencia fuerte: con la debil por omision, un gauge cuyo dueno se recolecta lee NaN (se vio en la prueba).
        Gauge.builder(METRICA + ".periodos_abiertos_incompletos", incompletos, AtomicLong::get)
                .strongReference(true)
                .register(metricas);
        Gauge.builder(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito, AtomicLong::get)
                .strongReference(true)
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.reconciliacion-cuotas.cron:0 50 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-reconciliacion-cuotas", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var v = reconciliacion.reconciliar(new Traza(traza));
            duracion.record(v.duracion());
            incompletos.set(v.incompletos());
            consultas.increment(v.consultas());
            reavisados.increment(v.reavisados());
            confirmados.increment(v.confirmados());
            sinRespuesta.increment(v.sinRespuesta());
            Object[] conteos = {
                v.consultas(),
                v.incompletos(),
                v.reavisados(),
                v.confirmados(),
                v.sinRespuesta(),
                v.duracion().toMillis()
            };
            String renglon =
                    "{} consultas, {} incompletos, {} re-avisados, {} confirmados, {} sin respuesta de aportes, {} ms";
            if (v.sinRespuesta() > 0) {
                vueltasError.increment();
                LOG.warn("R8-18 · reconciliacion de cuotas en ERROR: " + renglon, conteos);
            } else if (v.cortada()) {
                vueltasCortadas.increment();
                LOG.warn("R8-21 · reconciliacion de cuotas CORTADA por el plazo: " + renglon, conteos);
            } else {
                vueltasOk.increment();
                ultimoExito.set(reloj.ahora().getEpochSecond());
                LOG.info("R8-18 · reconciliacion de cuotas OK: " + renglon, conteos);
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
