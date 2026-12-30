package bo.aportaya.entregas.trabajos;

import bo.aportaya.entregas.aplicacion.EntregaAutomatica;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Retoma las sagas de entrega automatica que quedaron esperando: el turno llego despues del aviso, o {@code aportes}
 * no respondio. Una sola replica a la vez (ShedLock, ADR-018); aunque corrieran dos, el fondeo es unico por turno.
 */
@Component
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class BarridoDeEntregaAutomatica {

    private final EntregaAutomatica entregaAutomatica;
    private final Duration espera;
    private final int tanda;
    private final AtomicInteger retenidas = new AtomicInteger();
    private final AtomicInteger atascadas = new AtomicInteger();
    private final AtomicInteger fallidas = new AtomicInteger();
    private final MeterRegistry metricas;

    public BarridoDeEntregaAutomatica(
            EntregaAutomatica entregaAutomatica,
            @Value("${aportaya.entrega-automatica.espera-entre-intentos}") Duration espera,
            @Value("${aportaya.entrega-automatica.tanda}") int tanda,
            MeterRegistry metricas) {
        this.entregaAutomatica = entregaAutomatica;
        this.espera = espera;
        this.tanda = tanda;
        this.metricas = metricas;
        Gauge.builder("aportaya.entregas.periodos_retenidos_sin_titular", retenidas, AtomicInteger::get)
                .description("Periodos recaudados cuyo turno ya no tiene dueño: la plata espera en el grupo")
                .strongReference(true)
                .register(metricas);
    }

    @Scheduled(fixedDelayString = "${aportaya.entrega-automatica.intervalo-del-barrido}")
    @SchedulerLock(name = "entregas.entrega-automatica.barrido", lockAtMostFor = "PT5M")
    public void barrer() {
        entregaAutomatica.barrer(espera, tanda);
        retenidas.set(entregaAutomatica.retenidas());
    }

    /**
     * Sin candado: cada replica mide lo mismo de la base. Se registran con la primera medicion: naciendo en 0, cada
     * reinicio daria por resuelta una alarma que sigue activa.
     */
    @Scheduled(fixedDelayString = "${aportaya.entrega-automatica.intervalo-del-barrido}")
    public void medir() {
        atascadas.set(entregaAutomatica.atascadas());
        fallidas.set(entregaAutomatica.fallidas());
        Gauge.builder("aportaya.entregas.periodos_atascados", atascadas, AtomicInteger::get)
                .description(
                        "Entregas automaticas que siguen fallando despues de varios intentos: las mira Operaciones")
                .strongReference(true)
                .register(metricas);
        Gauge.builder("aportaya.entregas.periodos_fallidos", fallidas, AtomicInteger::get)
                .description("Entregas automaticas con un rechazo definitivo: las tiene que resolver una persona")
                .strongReference(true)
                .register(metricas);
    }
}
