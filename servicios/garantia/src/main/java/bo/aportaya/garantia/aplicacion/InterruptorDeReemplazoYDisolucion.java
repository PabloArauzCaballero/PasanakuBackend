package bo.aportaya.garantia.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * CU-66 y CU-67 · apagados mientras no terminen de hacer lo que dicen: ejecutar un reemplazo todavia no le cambia el
 * titular al cupo y cerrar una disolucion todavia no le paga a nadie (condicion 64-B). Apagado, pedir, aprobar y
 * ejecutar se rechazan ANTES de leer o escribir nada. Leer lo ya iniciado y cancelarlo NO pasan por aca.
 *
 * <p>Solo el texto {@code true} enciende: si la variable falta, esta vacia o mal escrita, queda apagado. El arranque deja dicho como quedo.
 */
@Component
public class InterruptorDeReemplazoYDisolucion {

    private static final Logger BITACORA = LoggerFactory.getLogger(InterruptorDeReemplazoYDisolucion.class);

    private final boolean habilitado;

    public InterruptorDeReemplazoYDisolucion(
            @Value("${aportaya.garantia.reemplazo-y-disolucion.habilitado:false}") String habilitado) {
        this.habilitado = "true".equalsIgnoreCase(habilitado.strip());
        BITACORA.info("REEMPLAZO_Y_DISOLUCION_HABILITADO={} en garantia", this.habilitado);
    }

    public boolean habilitado() {
        return habilitado;
    }

    void exigirReemplazo() {
        if (!habilitado) {
            throw new ErrorDeNegocio(
                    CodigoError.de(66, 9), "Todavía no está disponible reemplazar a un participante. No cambió nada.");
        }
    }

    void exigirDisolucion() {
        if (!habilitado) {
            throw new ErrorDeNegocio(
                    CodigoError.de(67, 7), "Todavía no está disponible disolver un grupo. No cambió nada.");
        }
    }
}
