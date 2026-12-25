package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.AsientosSinBilleteraRepositorio.Pendiente;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Las entregas y coberturas asentadas antes de que el asiento y la billetera salieran juntos. Por cada una escribe el movimiento
 * que falta, enlazado a su asiento; no edita ni borra nada. Es idempotente (un movimiento por hecho, en la base), asi que dos
 * replicas o una segunda corrida no mueven la plata dos veces. Primero las coberturas: son lo que despues sale en la entrega.
 * Las recorre todas de a paginas, para que las que no se pueden completar no tapen a las demas.
 *
 * <p><b>Apagado por omision</b>: mueve saldos que ya existen. Se enciende despues de que una persona de Contabilidad revise
 * {@code despliegue/diagnosticos/grupos_con_billetera_distinta_del_mayor.sql}; puede quedar encendido.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.completar-billeteras.habilitado", havingValue = "true")
public class CompletarBilleteras {

    private static final Logger LOG = LoggerFactory.getLogger(CompletarBilleteras.class);
    private static final int POR_PAGINA = 200;

    private final AsentarConBilletera hechos;

    public CompletarBilleteras(AsentarConBilletera hechos) {
        this.hechos = hechos;
    }

    @Scheduled(cron = "${aportaya.contabilidad.completar-billeteras.cron}", zone = "America/La_Paz")
    public void correr() {
        for (HechoConBilletera hecho : HechoConBilletera.values()) {
            long ultimo = 0;
            List<Pendiente> pagina;
            do {
                pagina = hechos.sinBilletera(hecho, ultimo, POR_PAGINA);
                for (Pendiente p : pagina) {
                    completar(hecho, p);
                    ultimo = p.numero();
                }
            } while (pagina.size() == POR_PAGINA);
        }
    }

    private void completar(HechoConBilletera hecho, Pendiente p) {
        try {
            var salida = hechos.completar(hecho, p.asientoId());
            LOG.info("{} completada en la billetera: asiento={}, {}", hecho, p.asientoId(), salida.resultado());
        } catch (RuntimeException fallo) {
            // Una que no se puede completar no frena a las demas. Sin saldo significa que esa plata ya se gasto otra
            // vez.
            LOG.error("{} SIN completar en la billetera: asiento={}, {}", hecho, p.asientoId(), fallo.getMessage());
        }
    }
}
