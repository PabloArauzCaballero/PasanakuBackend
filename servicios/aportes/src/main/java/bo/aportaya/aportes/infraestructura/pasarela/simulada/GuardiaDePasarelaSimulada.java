package bo.aportaya.aportes.infraestructura.pasarela.simulada;

import bo.aportaya.plataforma.dominio.InterruptorDeDineroReal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Fail-closed (regla 90.3.4): fuera de {@code local} y {@code test} la pasarela SIMULADA solo es legitima con el
 * interruptor de dinero real APAGADO ({@value InterruptorDeDineroReal#PROPIEDAD}=false: la beta cerrada de D30,
 * donde nadie paga con plata real y el simulador es el unico proveedor). Con el interruptor ENCENDIDO el simulador
 * daria por «cobradas» ordenes que ningun banco vio, y el arranque se niega diciendo que propiedad cambiar.
 */
@Component
@Profile("!local & !test")
@ConditionalOnProperty(name = "aportaya.aportes.pasarela.modo", havingValue = "simulada", matchIfMissing = true)
public class GuardiaDePasarelaSimulada {

    public GuardiaDePasarelaSimulada(InterruptorDeDineroReal dineroReal) {
        if (dineroReal.habilitado()) {
            throw new IllegalStateException(
                    "aportaya.aportes.pasarela.modo=simulada con aportaya.dinero-real.habilitado=true: la pasarela"
                            + " simulada no cobra dinero real. Use aportaya.aportes.pasarela.modo=real (adaptador en"
                            + " infraestructura/pasarela/real) o apague el dinero real (beta cerrada).");
        }
    }
}
