package bo.aportaya.aportes.infraestructura.pasarela.real;

import bo.aportaya.plataforma.dominio.InterruptorDeDineroReal;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Marcador del adaptador real: con {@code aportaya.aportes.pasarela.modo=real} el arranque se niega mientras no
 * exista adaptador, en vez de caer en un {@code NoSuchBeanDefinitionException} opaco, y con el dinero real apagado
 * (D30) se niega primero por eso. Al agregar el adaptador real (ver {@code docs/operacion/pasarela-real-como-enchufar.md})
 * se BORRA esta clase; el adaptador nuevo debe llamar a {@link InterruptorDeDineroReal#exigirHabilitado} antes de
 * hablar con el proveedor (lo exige {@code ArquitecturaTest}).
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.pasarela.modo", havingValue = "real")
public class PasarelaRealNoImplementada {

    public PasarelaRealNoImplementada(InterruptorDeDineroReal dineroReal) {
        if (!dineroReal.habilitado()) {
            throw new IllegalStateException(
                    "aportaya.aportes.pasarela.modo=real con aportaya.dinero-real.habilitado=false (AP-CU99-07): con"
                            + " el dinero real apagado solo opera la pasarela simulada (modo=simulada).");
        }
        throw new IllegalStateException(
                "aportaya.aportes.pasarela.modo=real pero no hay adaptador real de la pasarela: implemente"
                        + " PasarelaDePagos e InterpreteDeWebhook en infraestructura/pasarela/real"
                        + " (docs/operacion/pasarela-real-como-enchufar.md).");
    }
}
