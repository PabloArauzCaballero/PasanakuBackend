package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.EscalamientoDeSolicitudes;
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
 * El disparador de {@link EscalamientoDeSolicitudes} (D7). <b>No decide nada</b>: arma la traza, llama al caso de uso y
 * deja constancia. Corre cada hora: el plazo es de 48 h y una vuelta atrasada solo retrasa el aviso, no lo pierde.
 *
 * <p>El lock ahorra trabajo, no da la correccion: lo que impide escalar dos veces es la precondicion del {@code UPDATE}.
 * Visibilidad (96.7.4): una linea por vuelta con el conteo (tambien cero) y los medidores
 * {@code aportaya.grupos.escalamiento_solicitudes.vueltas{resultado}}, {@code …escaladas} y
 * {@code …ultimo_exito_epoch_segundos}. Solo ids y conteos: ningun dato de personas (90.2.1).
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class EscalamientoDeSolicitudesDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(EscalamientoDeSolicitudesDiaria.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.escalamiento_solicitudes";

    private final EscalamientoDeSolicitudes escalamiento;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter escaladas;
    private final AtomicLong ultimoExito = new AtomicLong();

    public EscalamientoDeSolicitudesDiaria(
            EscalamientoDeSolicitudes escalamiento, Reloj reloj, MeterRegistry metricas) {
        this.escalamiento = escalamiento;
        this.reloj = reloj;
        this.vueltasOk = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "ok")
                .description("Vueltas del escalamiento de solicitudes de ingreso")
                .register(metricas);
        this.vueltasError = Counter.builder(METRICA + ".vueltas")
                .tag("resultado", "error")
                .description("Vueltas del escalamiento de solicitudes de ingreso")
                .register(metricas);
        this.escaladas = Counter.builder(METRICA + ".escaladas")
                .description("Solicitudes de ingreso que escalaron al backoffice")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.escalamiento-solicitudes.cron:0 15 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-escalamiento-solicitudes", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var hoy = escalamiento.escalarLasVencidas(new Traza(traza));
            hoy.forEach(id -> LOG.info("D7 · solicitud {} escalada al backoffice", id));
            escaladas.increment(hoy.size());
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info("D7 · vuelta del escalamiento de solicitudes OK: {} escalada(s)", hoy.size());
        } catch (RuntimeException fallo) {
            // La vuelta siguiente retoma: lo que no escalo sigue PENDIENTE y vencido. Solo la clase: el mensaje de una
            // excepcion de la base puede traer valores de una fila.
            vueltasError.increment();
            LOG.warn(
                    "D7 · la vuelta del escalamiento de solicitudes fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
