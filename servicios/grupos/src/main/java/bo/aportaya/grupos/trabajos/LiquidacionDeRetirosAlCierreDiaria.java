package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.CU65Retirarse;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S4.M4 · el disparador de {@link CU65Retirarse#liquidarAlCierre}: quien se retiro sin haber cobrado recupera lo
 * aportado al cierre del ciclo sin que nadie tenga que aprobarlo. No decide nada: arma la traza, llama al caso de uso y
 * deja constancia. La correccion no la da el lock sino la precondicion de la escritura. Un fallo no se escapa del
 * {@code @Scheduled}: se reintenta en la vuelta siguiente. Solo ids y conteos (regla 90.2.1).
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class LiquidacionDeRetirosAlCierreDiaria {

    private static final Logger LOG = LoggerFactory.getLogger(LiquidacionDeRetirosAlCierreDiaria.class);

    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.liquidacion_de_retiros";

    private final CU65Retirarse retiros;
    private final Reloj reloj;
    private final int limite;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter liquidados;
    private final AtomicLong ultimoExito = new AtomicLong();

    public LiquidacionDeRetirosAlCierreDiaria(
            CU65Retirarse retiros,
            Reloj reloj,
            MeterRegistry metricas,
            @Value("${aportaya.grupos.trabajos.liquidacion-de-retiros.limite:100}") int limite) {
        this.retiros = retiros;
        this.reloj = reloj;
        this.limite = limite;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.liquidados = Counter.builder(METRICA + ".liquidados")
                .description("Retiros voluntarios saldados al cierre del ciclo")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.liquidacion-de-retiros.cron:0 */15 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-liquidacion-de-retiros", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            ContextoSesion sistema = ContextoSesion.deSistema(
                    UUID.nameUUIDFromBytes("grupos.liquidacion-de-retiros".getBytes(StandardCharsets.UTF_8)),
                    new Traza(traza));
            int saldados = retiros.liquidarAlCierre(limite, sistema);
            liquidados.increment(saldados);
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info("H3.S4.M4 · vuelta de liquidacion de retiros OK: {} saldado(s)", saldados);
        } catch (RuntimeException fallo) {
            vueltasError.increment();
            LOG.warn(
                    "H3.S4.M4 · la vuelta de liquidacion de retiros fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
