package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.MantenimientoDeParticionesDeWebhook;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * F1.L1.M16 · el disparador mensual de la retencion de 24 meses (P-15) de {@code webhook_pasarela}: crea la particion de
 * los meses que vienen y suelta (DETACH + DROP, nunca DELETE) las vencidas. Corre el dia 1 de cada mes a las 03:30 de La
 * Paz y, por si ese dia la base no estaba, tambien cada dia 8 y 15: la funcion es idempotente, asi que repetir es gratis.
 * <b>El lock ahorra trabajo, no da la correccion</b>: dos replicas a la vez no duplican nada porque la funcion no
 * encuentra nada por hacer la segunda vez.
 *
 * <p>Metricas ({@code aportaya.aportes.webhook.particiones}, etiqueta {@code accion}): {@code creadas}, {@code sueltas},
 * {@code eliminadas}, {@code claves_purgadas}, {@code pendientes}, y {@code fallos} cuando la corrida lanza.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class MantenimientoMensualDeWebhooks {

    private static final Logger LOG = LoggerFactory.getLogger(MantenimientoMensualDeWebhooks.class);

    /** Identifica al proceso en la bitacora. Es el mismo siempre: es el mismo control. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000116");

    static final String METRICA = "aportaya.aportes.webhook.particiones";

    private final MantenimientoDeParticionesDeWebhook mantenimiento;
    private final MeterRegistry metricas;
    private final Reloj reloj;
    private final boolean eliminar;

    public MantenimientoMensualDeWebhooks(
            MantenimientoDeParticionesDeWebhook mantenimiento,
            MeterRegistry metricas,
            Reloj reloj,
            @Value("${aportaya.aportes.webhook.eliminar-particiones-sueltas:false}") boolean eliminar) {
        this.mantenimiento = mantenimiento;
        this.metricas = metricas;
        this.reloj = reloj;
        this.eliminar = eliminar;
    }

    @Scheduled(
            cron = "${aportaya.aportes.trabajos.webhook-particiones.cron:0 30 3 1,8,15 * *}",
            zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-webhook-particiones", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var r = mantenimiento.correr(
                    ContextoSesion.deSistema(
                            PROCESO, new Traza(UUID.randomUUID().toString())),
                    reloj.hoy(),
                    eliminar);
            contar("creadas", r.creadas());
            contar("sueltas", r.sueltas());
            contar("eliminadas", r.eliminadas());
            long indicesPurgados = r.clavesPurgadas();
            contar("claves_purgadas", indicesPurgados);
            contar("pendientes", r.pendientes());
            // Solo conteos: nunca el contenido de un aviso (regla 90.2.1).
            LOG.info(
                    "P-15 · particiones de webhook: creadas={} sueltas={} eliminadas={} indices_purgados={} pendientes={}",
                    r.creadas(),
                    r.sueltas(),
                    r.eliminadas(),
                    indicesPurgados,
                    r.pendientes());
        } catch (RuntimeException fallo) {
            // La proxima corrida retoma: la funcion es idempotente y lo vencido sigue vencido.
            metricas.counter(METRICA, "accion", "fallos").increment();
            LOG.warn(
                    "P-15 · el mantenimiento de particiones de webhook fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }

    private void contar(String accion, long n) {
        if (n > 0) {
            metricas.counter(METRICA, "accion", accion).increment(n);
        }
    }
}
