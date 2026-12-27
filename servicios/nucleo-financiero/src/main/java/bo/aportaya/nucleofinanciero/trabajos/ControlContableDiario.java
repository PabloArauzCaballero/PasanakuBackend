package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.CU230ControlarElLibro;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Corre el control contable dos veces por noche (CU-230). Las alarmas no salen de aca: ALR-47 lee los casos y ALR-48 la
 * constancia, y asi la segunda salta tambien si este trabajo dejo de correr.
 */
@Component
public class ControlContableDiario {

    private static final Logger LOG = LoggerFactory.getLogger(ControlContableDiario.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-0000000000e8");

    private final CU230ControlarElLibro control;

    public ControlContableDiario(CU230ControlarElLibro control) {
        this.control = control;
    }

    @Scheduled(cron = "${aportaya.contabilidad.control-diario.cron}", zone = "America/La_Paz")
    public void correr() {
        var r = control.correr(
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString())));
        var c = r.control();
        if (c.distintas() > 0) {
            LOG.error(
                    "control contable: {} de {} comparaciones distintas, {} sin dato, {} casos nuevos",
                    c.distintas(),
                    c.comparaciones(),
                    c.sinDato(),
                    r.casosNuevos());
        } else {
            LOG.info(
                    "control contable: {} comparaciones, {} sin dato, ninguna distinta",
                    c.comparaciones(),
                    c.sinDato());
        }
    }
}
