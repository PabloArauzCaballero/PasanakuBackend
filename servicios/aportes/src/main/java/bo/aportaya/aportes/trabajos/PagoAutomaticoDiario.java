package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.aplicacion.PagoAutomaticoAlVencer;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · el disparador diario del pago automatico de la cuota. <b>No decide nada</b>: arma el contexto de sistema y
 * llama a {@link PagoAutomaticoAlVencer#correr}. Corre a las 00:30 La Paz, antes de la mora (01:15): una cuota que se
 * cobra aca ya no llega impaga al vencimiento de la gracia. El lock ahorra trabajo; lo que impide dos cobros es la clave
 * {@code auto:<obligacionId>} del cobro.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class PagoAutomaticoDiario {

    private static final Logger LOG = LoggerFactory.getLogger(PagoAutomaticoDiario.class);

    /** Identifica al proceso en la bitacora. */
    static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000031");

    private final PagoAutomaticoAlVencer pagoAutomatico;

    public PagoAutomaticoDiario(PagoAutomaticoAlVencer pagoAutomatico) {
        this.pagoAutomatico = pagoAutomatico;
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.pago-automatico.cron:0 30 0 * * *}", zone = "America/La_Paz")
    @SchedulerLock(name = "aportes-pago-automatico", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var r = pagoAutomatico.correr(ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString())));
            // Solo conteos: nunca montos ni personas (regla 90.2.1).
            LOG.info(
                    "pago automatico · cobradas={} insuficientes={} sinDatos={} fallidas={}",
                    r.cobradas(),
                    r.saldoInsuficiente(),
                    r.sinDatos(),
                    r.fallidas());
        } catch (RuntimeException fallo) {
            LOG.warn("pago automatico · la corrida fallo: {}", fallo.getClass().getSimpleName());
        }
    }
}
