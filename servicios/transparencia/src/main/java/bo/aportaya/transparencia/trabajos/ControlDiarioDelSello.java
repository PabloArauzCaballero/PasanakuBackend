package bo.aportaya.transparencia.trabajos;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.ControlDeAsientosSinSellar;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-72 · Una vez por dia busca asientos sin sellar y lo dice: WARN con los grupos y dos medidas. Si no pudo preguntar
 * cuenta un error y NO mueve el ultimo exito: que el control deje de correr tambien se tiene que notar. Nunca importes ni
 * personas (regla 90.2). Las dos medidas no existen hasta la primera vuelta buena: tras un reinicio, un cero diria «todo
 * sellado» sin haber mirado.
 */
@Component
public class ControlDiarioDelSello {

    static final String METRICA = "aportaya.transparencia.control_del_sello";

    private static final Logger BITACORA = LoggerFactory.getLogger(ControlDiarioDelSello.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-00000000a5e8");
    private static final int GRUPOS_EN_EL_AVISO = 20;

    private final ControlDeAsientosSinSellar control;
    private final Reloj reloj;
    private final MeterRegistry metricas;
    private volatile double sinSellar = Double.NaN;
    private volatile double ultimoExito = Double.NaN;

    public ControlDiarioDelSello(ControlDeAsientosSinSellar control, Reloj reloj, MeterRegistry metricas) {
        this.control = control;
        this.reloj = reloj;
        this.metricas = metricas;
        Gauge.builder(METRICA + ".asientos_sin_sellar", this, c -> c.sinSellar)
                .strongReference(true)
                .register(metricas);
        Gauge.builder(METRICA + ".ultimo_exito_epoch_segundos", this, c -> c.ultimoExito)
                .strongReference(true)
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.sello-por-periodo.control.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "transparencia-control-del-sello", lockAtMostFor = "PT30M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var faltan = control.revisar(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            if (faltan.isEmpty()) {
                vuelta("error");
                BITACORA.warn(
                        "CU-72 · control del sello: nucleo-financiero o aportes no contesto, no se sabe si falta sellar algo");
                return;
            }
            anotar(faltan.get());
        } catch (RuntimeException fallo) {
            vuelta("error");
            BITACORA.warn(
                    "CU-72 · control del sello: fallo con {}", fallo.getClass().getSimpleName());
        }
    }

    private void anotar(Map<UUID, Integer> faltan) {
        long total = faltan.values().stream().mapToLong(Integer::longValue).sum();
        sinSellar = total;
        ultimoExito = reloj.ahora().getEpochSecond();
        vuelta("ok");
        if (total > 0) {
            BITACORA.warn(
                    "CU-72 · control del sello: {} asiento(s) sin sellar en {} grupo(s): {}",
                    total,
                    faltan.size(),
                    faltan.keySet().stream().limit(GRUPOS_EN_EL_AVISO).toList());
        }
    }

    private void vuelta(String resultado) {
        metricas.counter(METRICA + ".vueltas", "resultado", resultado).increment();
    }
}
