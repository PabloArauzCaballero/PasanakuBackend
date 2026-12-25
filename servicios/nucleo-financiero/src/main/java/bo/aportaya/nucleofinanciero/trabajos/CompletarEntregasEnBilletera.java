package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeEntregas;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Las entregas asentadas antes de que el asiento y la billetera salieran juntos: el mayor bajo y la billetera del grupo no.
 * Por cada una escribe el movimiento que falta, enlazado a su asiento; no edita ni borra nada. Es idempotente (una salida
 * por entrega, en la base), asi que dos replicas o una segunda corrida no mueven la plata dos veces. Cuando no queda
 * ninguna, no hace nada.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class CompletarEntregasEnBilletera {

    private static final Logger LOG = LoggerFactory.getLogger(CompletarEntregasEnBilletera.class);
    private static final int POR_CORRIDA = 200;

    private final ConsumoDeEntregas entregas;

    public CompletarEntregasEnBilletera(ConsumoDeEntregas entregas) {
        this.entregas = entregas;
    }

    @Scheduled(cron = "${aportaya.contabilidad.completar-entregas.cron:0 20 * * * *}", zone = "America/La_Paz")
    public void correr() {
        for (UUID asiento : entregas.sinBilletera(POR_CORRIDA)) {
            try {
                var salida = entregas.completar(asiento);
                LOG.info("entrega completada en la billetera del grupo: asiento={}, {}", asiento, salida.resultado());
            } catch (RuntimeException fallo) {
                // Una que no se puede completar no frena a las demas. Sin saldo significa que esa plata ya se gasto
                // otra vez.
                LOG.error(
                        "entrega SIN completar en la billetera del grupo: asiento={}, {}", asiento, fallo.getMessage());
            }
        }
    }
}
