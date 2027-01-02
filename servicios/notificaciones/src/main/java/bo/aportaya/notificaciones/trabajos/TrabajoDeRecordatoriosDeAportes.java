package bo.aportaya.notificaciones.trabajos;

import bo.aportaya.notificaciones.aplicacion.RecordatoriosDeAportes;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H1.S4.M3 (D-16) · dispara {@link RecordatoriosDeAportes} varias veces por día, en la zona horaria de la plataforma. Una
 * sola réplica a la vez (ShedLock); aunque corrieran dos, la clave de cada aviso impide el duplicado. Corre como el
 * sistema, con una traza propia por vuelta (el contexto de actor viaja con el trabajo, regla 96.7.5).
 *
 * <p>APAGADO por omisión ({@code aportaya.notificaciones.recordatorios-de-aportes.habilitado}): no hay escalera sembrada; encenderlo es decisión de despliegue. Cada vuelta reintenta lo que la anterior no pudo.
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.recordatorios-de-aportes.habilitado", havingValue = "true")
public class TrabajoDeRecordatoriosDeAportes {

    private static final Logger LOG = LoggerFactory.getLogger(TrabajoDeRecordatoriosDeAportes.class);

    static final String METRICA = "aportaya.notificaciones.recordatorios";

    private final RecordatoriosDeAportes recordatorios;
    private final ZoneId zona;
    /** Sin ninguna vuelta limpia todavia: NaN, que no es «hace mucho» ni «recien» (ALR-87). */
    private final AtomicReference<Double> ultimoExito = new AtomicReference<>(Double.NaN);

    private final AtomicReference<Double> ultimoRechazo = new AtomicReference<>(Double.NaN);
    private final Counter sinTitular;
    private final Counter fallos;
    private final Counter cortadas;

    public TrabajoDeRecordatoriosDeAportes(
            RecordatoriosDeAportes recordatorios,
            @Value("${aportaya.zona-horaria}") String zona,
            MeterRegistry metricas) {
        this.recordatorios = recordatorios;
        this.zona = ZoneId.of(zona);
        Gauge.builder(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito, AtomicReference::get)
                .strongReference(true)
                .register(metricas);
        Gauge.builder(METRICA + ".ultimo_rechazo_epoch_segundos", ultimoRechazo, AtomicReference::get)
                .strongReference(true)
                .register(metricas);
        this.sinTitular = Counter.builder(METRICA + ".sin_titular").register(metricas);
        this.fallos = Counter.builder(METRICA + ".fallos").register(metricas);
        this.cortadas = Counter.builder(METRICA + ".cortadas").register(metricas);
    }

    @Scheduled(cron = "${aportaya.notificaciones.recordatorios-de-aportes.cron}", zone = "${aportaya.zona-horaria}")
    @SchedulerLock(name = "notificaciones.recordatorios-de-aportes", lockAtMostFor = "PT30M")
    public void recordar() {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        try {
            var resumen = recordatorios.ejecutar(LocalDateTime.now(zona), sistema);
            LOG.info("recordatorios de aportes: {}", resumen);
            fallos.increment(resumen.fallos() + resumen.conGruposCaido());
            sinTitular.increment(resumen.sinTitular());
            if (resumen.filasRechazadas() > 0) {
                ultimoRechazo.set((double) Instant.now().getEpochSecond());
            }
            if (resumen.estado() == RecordatoriosDeAportes.Estado.CORTADO) {
                cortadas.increment();
            }
            if (resumen.limpia()) {
                ultimoExito.set((double) Instant.now().getEpochSecond());
            }
        } catch (RuntimeException fallo) {
            cortadas.increment();
            // Una vuelta caida no tumba el planificador: la proxima lo reintenta (lo ya avisado no se repite).
            LOG.error(
                    "recordatorios de aportes: la vuelta fallo ({})",
                    fallo.getClass().getSimpleName());
        }
    }
}
