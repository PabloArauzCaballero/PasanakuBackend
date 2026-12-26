package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.ControlarSaldosContables;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Corre el control de saldos contables todos los dias. La alarma no sale de aca: lee la constancia, y asi tambien salta si este
 * trabajo dejo de correr. Dos replicas dejan dos constancias, que no molestan.
 */
@Component
public class ControlDeSaldosContables {

    private static final Logger LOG = LoggerFactory.getLogger(ControlDeSaldosContables.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000f7");

    private final ControlarSaldosContables control;

    public ControlDeSaldosContables(ControlarSaldosContables control) {
        this.control = control;
    }

    @Scheduled(cron = "${aportaya.contabilidad.control-de-saldos.cron}", zone = "America/La_Paz")
    public void correr() {
        var r = control.correr(
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString())));
        if (r.distintas() > 0) {
            LOG.error("{} de {} cuentas contables con un saldo distinto del mayor", r.distintas(), r.revisadas());
        } else {
            LOG.info("{} cuentas contables, todas con el saldo del mayor", r.revisadas());
        }
    }
}
