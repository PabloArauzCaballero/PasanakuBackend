package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.InicioAutomaticoDeGrupos;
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
 * F3.S4.M2 · el disparador de {@link InicioAutomaticoDeGrupos}. No decide nada: arma la traza, llama al caso de uso y
 * deja constancia. El lock ahorra trabajo, no da la correccion (la da la precondicion del inicio); el tiempo maximo del
 * lock acota una vuelta colgada. Un fallo no se escapa del {@code @Scheduled}: lo que no arranco se reintenta en la
 * vuelta siguiente. Solo ids y conteos (regla 90.2.1).
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class InicioAutomaticoDeGruposDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(InicioAutomaticoDeGruposDiaria.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.inicio_automatico";

    private final InicioAutomaticoDeGrupos inicio;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter iniciados;
    private final AtomicLong ultimoExito = new AtomicLong();

    public InicioAutomaticoDeGruposDiaria(InicioAutomaticoDeGrupos inicio, Reloj reloj, MeterRegistry metricas) {
        this.inicio = inicio;
        this.reloj = reloj;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.iniciados = Counter.builder(METRICA + ".iniciados")
                .description("Grupos que pasaron a CONFORMADO al completarse sus cupos")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.inicio-automatico.cron:0 */5 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-inicio-automatico", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var vuelta = inicio.iniciarLosCompletos(new Traza(traza));
            iniciados.increment(vuelta.iniciados().size());
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info(
                    "F3.S4.M2 · vuelta de inicio automatico OK: {} iniciado(s), {} con reintento pendiente",
                    vuelta.iniciados().size(),
                    vuelta.fallidos().size());
        } catch (RuntimeException fallo) {
            vueltasError.increment();
            LOG.warn(
                    "F3.S4.M2 · la vuelta de inicio automatico fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
