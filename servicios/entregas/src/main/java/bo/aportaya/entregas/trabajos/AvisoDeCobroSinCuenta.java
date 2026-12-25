package bo.aportaya.entregas.trabajos;

import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Dispara {@link AvisarCobroSinCuenta} cada hora, de dia. <b>No decide nada.</b> Una sola replica a la vez. */
@Component
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class AvisoDeCobroSinCuenta {

    private static final Logger BITACORA = LoggerFactory.getLogger(AvisoDeCobroSinCuenta.class);

    private final AvisarCobroSinCuenta avisar;
    private final int tanda;
    private final Duration entreMiradas;
    private final AtomicInteger esperando = new AtomicInteger();

    public AvisoDeCobroSinCuenta(
            AvisarCobroSinCuenta avisar,
            @Value("${aportaya.cobro-sin-cuenta.tanda}") int tanda,
            @Value("${aportaya.cobro-sin-cuenta.entre-miradas}") Duration entreMiradas,
            MeterRegistry metricas) {
        this.avisar = avisar;
        this.tanda = tanda;
        this.entreMiradas = entreMiradas;
        Gauge.builder("aportaya.entregas.turnos_sin_cuenta_de_cobro", esperando, AtomicInteger::get)
                .description("Pozos completos de quien ya recibio el ultimo recordatorio y sigue sin cobrar")
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.cobro-sin-cuenta.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "entregas.cobro-sin-cuenta", lockAtMostFor = "PT15M")
    public void correr() {
        int avisos = avisar.correr(tanda, entreMiradas);
        esperando.set(avisar.esperandoCuenta());
        BITACORA.info("cobro sin cuenta: {} avisos, {} esperan sin mas recordatorios", avisos, esperando.get());
    }
}
