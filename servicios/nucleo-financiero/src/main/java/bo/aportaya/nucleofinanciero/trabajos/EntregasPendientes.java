package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.EntregaDeLoRecuperado;
import bo.aportaya.nucleofinanciero.aplicacion.EntregarLoPendiente;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** CU-245 · solo corre con la entrega encendida. Repetirlo no entrega dos veces: la clave es por acto. */
@Component
@ConditionalOnProperty(name = "aportaya.restituciones.devolver.habilitado", havingValue = "true")
public class EntregasPendientes {

    private static final Logger LOG = LoggerFactory.getLogger(EntregasPendientes.class);
    private static final int TANDA = 500;

    private final EntregarLoPendiente entregas;

    public EntregasPendientes(EntregarLoPendiente entregas) {
        this.entregas = entregas;
    }

    @Scheduled(cron = "${aportaya.restituciones.entregas.cron:0 2/10 * * * *}", zone = "America/La_Paz")
    public void correr() {
        var traza = new Traza(UUID.randomUUID().toString());
        var quedan = new ArrayList<UUID>();
        UUID ultimo = null;
        List<UUID> tanda;
        // Se recorren todos: los que hoy no se pueden entregar no tapan a los que vienen detras.
        do {
            tanda = entregas.pendientes(ultimo, TANDA, traza);
            for (UUID acto : tanda) {
                ultimo = acto;
                if (!entregado(acto, traza)) {
                    quedan.add(acto);
                }
            }
        } while (tanda.size() == TANDA);
        if (!quedan.isEmpty()) {
            LOG.warn(
                    "CU-245 · {} cobro(s) sin entregar, ver docs/operacion/restituciones-por-entregar.sql. Primeros: {}",
                    quedan.size(),
                    quedan.subList(0, Math.min(quedan.size(), 20)));
        }
    }

    private boolean entregado(UUID acto, Traza traza) {
        try {
            return entregas.entregar(acto, traza) == EntregaDeLoRecuperado.Resultado.ENTREGADO;
        } catch (RuntimeException fallo) {
            // Uno con problemas no frena a los demas; la vuelta siguiente lo retoma.
            LOG.warn(
                    "CU-245 · acto {}: no se pudo entregar ({})",
                    acto,
                    fallo.getClass().getSimpleName());
            return false;
        }
    }
}
