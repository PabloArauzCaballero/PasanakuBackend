package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.ApagarPagosAutomaticos;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · el disparador diario del pago automatico de la cuota. <b>No decide nada</b>: arma el contexto de sistema y
 * llama a {@link PagoAutomaticoAlVencer#correr}. Corre a las 00:30 La Paz, antes de la mora (01:15): una cuota que se
 * pide aca no pasa a mora mientras espera el debito. El lock ahorra trabajo; lo que impide dos cobros es la clave del dia.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class PagoAutomaticoDiario {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoDiario.class);

    /** Identifica al proceso en la bitacora. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000031");

    /** Deberia ser cero: esas personas creen que su cuota se paga sola. */
    public static final String METRICA = "aportes.pago_automatico_sin_datos";

    private final AtomicInteger sinDatos = new AtomicInteger();
    private final PagoAutomaticoAlVencer pagoAutomatico;
    private final ApagarPagosAutomaticos apagar;
    private final DatosAjenosDelPagoAutomatico ajenos;

    public PagoAutomaticoDiario(
            PagoAutomaticoAlVencer pagoAutomatico,
            ApagarPagosAutomaticos apagar,
            DatosAjenosDelPagoAutomatico ajenos,
            MeterRegistry metricas) {
        Gauge.builder(METRICA, sinDatos, AtomicInteger::get)
                .description("Cuotas con el pago automatico encendido que la ultima corrida no pudo pedir")
                .register(metricas);
        this.pagoAutomatico = pagoAutomatico;
        this.apagar = apagar;
        this.ajenos = ajenos;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.pago-automatico.cron:0 30 0 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-pago-automatico", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var ctx = ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString()));
            if (!ajenos.conectado()) {
                sinDatos.set(0);
                int apagadas = apagar.correr(ctx);
                if (apagadas > 0) {
                    LOG.warn("pago automatico · no esta conectado: apagado y avisado a {} participacion(es)", apagadas);
                }
                return;
            }
            var r = pagoAutomatico.correr(ctx);
            // Solo conteos: nunca montos ni personas (regla 90.2.1).
            LOG.info(
                    "pago automatico · pedidas={} noCorresponde={} sinDatos={} fallidas={}",
                    r.pedidas(),
                    r.noCorresponde(),
                    r.sinDatos(),
                    r.fallidas());
            sinDatos.set(r.sinDatos() + r.fallidas());
        } catch (RuntimeException fallo) {
            // No se sabe cuantas quedaron sin pedir: que se note igual (ALR-62).
            sinDatos.accumulateAndGet(1, Math::max);
            LOG.warn("pago automatico · la corrida fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
