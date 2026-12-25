package bo.aportaya.grupos.trabajos;

import bo.aportaya.grupos.aplicacion.AvisarPedidosVencidos;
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
 * R-GRP-23 · el disparador de {@link AvisarPedidosVencidos}. No decide nada: arma la traza, llama al caso de uso y deja
 * constancia. Que cada aviso salga una vez lo da la precondicion del {@code UPDATE}, no el lock. Solo ids y conteos.
 */
@Component
@ConditionalOnProperty(name = "aportaya.grupos.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class AvisoDePedidosVencidosPorHora {

    private static final Logger LOG = LoggerFactory.getLogger(AvisoDePedidosVencidosPorHora.class);

    private static final int POR_VUELTA = 200;
    static final String CLAVE_TRAZA = "trazaId";
    static final String METRICA = "aportaya.grupos.pedidos_vencidos";

    private final AvisarPedidosVencidos avisar;
    private final Reloj reloj;
    private final Counter vueltasOk;
    private final Counter vueltasError;
    private final Counter avisados;
    private final AtomicLong ultimoExito = new AtomicLong();

    public AvisoDePedidosVencidosPorHora(AvisarPedidosVencidos avisar, Reloj reloj, MeterRegistry metricas) {
        this.avisar = avisar;
        this.reloj = reloj;
        this.vueltasOk =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "ok").register(metricas);
        this.vueltasError =
                Counter.builder(METRICA + ".vueltas").tag("resultado", "error").register(metricas);
        this.avisados = Counter.builder(METRICA + ".avisados")
                .description("Pedidos de cambiar al administrador que vencieron")
                .register(metricas);
        metricas.gauge(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito);
    }

    @Scheduled(cron = "${aportaya.grupos.trabajos.pedidos-vencidos.cron:0 25 * * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "grupos-pedidos-vencidos", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        String traza = UUID.randomUUID().toString();
        MDC.put(CLAVE_TRAZA, traza);
        try {
            var hoy = avisar.avisar(POR_VUELTA, new Traza(traza));
            hoy.forEach(id -> LOG.info("R-GRP-23 · pedido {} vencido y avisado", id));
            avisados.increment(hoy.size());
            vueltasOk.increment();
            ultimoExito.set(reloj.ahora().getEpochSecond());
            LOG.info("R-GRP-23 · vuelta de pedidos vencidos OK: {} avisado(s)", hoy.size());
        } catch (RuntimeException fallo) {
            vueltasError.increment();
            LOG.warn(
                    "R-GRP-23 · la vuelta de pedidos vencidos fallo: {}",
                    fallo.getClass().getSimpleName());
        } finally {
            MDC.remove(CLAVE_TRAZA);
        }
    }
}
