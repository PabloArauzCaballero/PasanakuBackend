package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.AperturaDePeriodos;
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
 * El disparador de {@link AperturaDePeriodos} (B-15). <b>No decide nada</b>: arma la traza, llama al caso de uso y deja
 * constancia.
 *
 * <p><b>El lock ahorra trabajo, no da la correccion.</b> Lo que impide abrir dos veces un periodo es la precondicion del
 * {@code UPDATE} ({@code estado = 'PROGRAMADO'}): una segunda replica, o un segundo disparo, no abre nada. Por eso corre
 * cada hora (R8-05) y no una vez al dia: si el servicio estaba caido a las 00:05, el periodo se abre en la hora siguiente
 * y no un dia tarde.
 *
 * <p><b>Visibilidad (R8-02, regla 96.7.4):</b> la traza de la vuelta va al MDC ({@code trazaId}, la misma clave que usa el
 * resto de la plataforma) mientras corre; cada vuelta deja un renglon con cuantos periodos abrio (tambien cero) y los
 * medidores {@code aportaya.grupos.apertura_periodos.vueltas{resultado}}, {@code …abiertos} y
 * {@code …ultimo_exito_epoch_segundos}. Solo ids y conteos: nunca montos ni personas (regla 90.2.1).
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class AperturaDePeriodosDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(AperturaDePeriodosDiaria.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.apertura_periodos";

    private final AperturaDePeriodos apertura;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter abiertos;
    private final AtomicLong ultimoExito = new AtomicLong();

    public AperturaDePeriodosDiaria(AperturaDePeriodos apertura, Reloj reloj, MeterRegistry metricas) {
        this.apertura = apertura;
        this.reloj = reloj;
        this.vueltasOk = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "ok")
                .description("Vueltas de la apertura de periodos")
                .register(metricas);
        this.vueltasError = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "error")
                .description("Vueltas de la apertura de periodos")
                .register(metricas);
        this.abiertos = Counter.builder(METRICA + ".abiertos")
                .description("Periodos que pasaron de PROGRAMADO a ABIERTO")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.apertura-periodos.cron:0 5 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-apertura-periodos", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var hoy = apertura.abrirLosDeHoy(new Traza(traza));
            hoy.forEach(id -> LOG.info("B-15 · periodo {} ABIERTO", id));
            abiertos.increment(hoy.size());
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info("B-15 · vuelta de apertura de periodos OK: {} abierto(s)", hoy.size());
        } catch (RuntimeException fallo) {
            // La vuelta siguiente retoma: lo que no se abrio sigue PROGRAMADO con su fecha cumplida. Solo la clase: el
            // mensaje de una excepcion de la base puede traer valores de una fila.
            vueltasError.increment();
            LOG.warn(
                    "B-15 · la vuelta de apertura de periodos fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
