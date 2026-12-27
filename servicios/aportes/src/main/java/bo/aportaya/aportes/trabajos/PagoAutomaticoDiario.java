package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.ApagarPagosAutomaticos;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.Duration;
import java.util.UUID;
import net.javacrumbs.shedlock.core.LockExtender;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · el disparador diario del pago automatico de la cuota. <b>No decide nada</b>: arma el contexto de sistema y
 * llama a {@link PagoAutomaticoAlVencer#correr}. La del dia es a las 00:30 La Paz, antes de la mora (01:15): una cuota que se
 * pide aca no pasa a mora mientras espera el debito. Se repite cada tres horas para lo que ese dia quedo sin pedir. El lock ahorra
 * trabajo; lo que impide dos cobros es la clave del dia.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class PagoAutomaticoDiario {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoDiario.class);

    /** Identifica al proceso en la bitacora. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000031");

    private static final String CANDADO = "PT10M";
    private static final String CANDADO_MINIMO = "PT30S";

    private final PagoAutomaticoAlVencer pagoAutomatico;
    private final ApagarPagosAutomaticos apagar;
    private final DatosAjenosDelPagoAutomatico ajenos;

    public PagoAutomaticoDiario(
            PagoAutomaticoAlVencer pagoAutomatico, ApagarPagosAutomaticos apagar, DatosAjenosDelPagoAutomatico ajenos) {
        this.pagoAutomatico = pagoAutomatico;
        this.apagar = apagar;
        this.ajenos = ajenos;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.pago-automatico.cron:0 30 0/3 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-pago-automatico", lockAtMostFor = CANDADO, lockAtLeastFor = CANDADO_MINIMO)
    public void correr() {
        try {
            var ctx = ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString()));
            if (!ajenos.conectado()) {
                int apagadas = apagar.correr(ctx);
                if (apagadas > 0) {
                    LOG.warn("pago automatico · no esta conectado: apagado y avisado a {} participacion(es)", apagadas);
                }
                return;
            }
            var r = pagoAutomatico.correr(ctx, PagoAutomaticoDiario::renovarElCandado);
            // Solo conteos: nunca montos ni personas (regla 90.2.1).
            LOG.info(
                    "pago automatico · pedidas={} noCorresponde={} sinDatos={} fallidas={}",
                    r.pedidas(),
                    r.noCorresponde(),
                    r.sinDatos(),
                    r.fallidas());
        } catch (RuntimeException fallo) {
            // Quedo la constancia de que se corto, o falta la de hoy: las dos suenan (ALR-62).
            LOG.warn("pago automatico · la corrida fallo: {}", fallo.getClass().getSimpleName());
        }
    }

    /**
     * Al arrancar con la funcion apagada se apaga enseguida a quien la tuviera, sin esperar a la corrida: nadie sigue creyendo que se
     * cobra solo, y ALR-62 no cuenta nada. Va sin candado: con dos replicas a la vez, cada uno se apaga y se avisa una vez.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        if (!ajenos.conectado()) {
            correr();
        }
    }

    /** Si el candado ya no es de esta replica, falla y la corrida se corta: la otra sigue sola. */
    private static void renovarElCandado() {
        LockExtender.extendActiveLock(Duration.parse(CANDADO), Duration.parse(CANDADO_MINIMO));
    }
}
