package bo.aportaya.garantia.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-66 y CU-67 · apagados por omision mientras no terminen de hacer lo que dicen: ejecutar un reemplazo todavia no le
 * cambia el titular al cupo (lo hace {@code grupos}) y disolver todavia no le paga a nadie (lo hace
 * {@code nucleo-financiero}). Apagado, la operacion se rechaza ANTES de leer o escribir nada: nunca queda un
 * «ejecutado» o un «cerrada» que no paso. No prenderlo hasta que las dos piezas existan (condicion 64-B).
 */
@Component
public class InterruptorDeReemplazoYDisolucion {

    private final boolean habilitado;

    public InterruptorDeReemplazoYDisolucion(
            @Value("${aportaya.garantia.reemplazo-y-disolucion.habilitado:false}") boolean habilitado) {
        this.habilitado = habilitado;
    }

    public boolean habilitado() {
        return habilitado;
    }

    void exigirReemplazo() {
        if (!habilitado) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 9),
                    "Todavia no se puede ejecutar un reemplazo: el cupo no cambiaria de titular. No cambio nada.");
        }
    }

    void exigirDisolucion() {
        if (!habilitado) {
            throw new ErrorDeNegocio(
                    CodigoError.de(67, 7),
                    "Todavia no se puede disolver un grupo: nadie recibiria su parte. No cambio nada.");
        }
    }
}
