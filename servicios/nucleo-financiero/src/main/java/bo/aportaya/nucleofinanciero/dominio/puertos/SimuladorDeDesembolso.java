package bo.aportaya.nucleofinanciero.dominio.puertos;

import java.util.UUID;

/**
 * Solo existe donde el proveedor de desembolso es el doble de prueba: decide como termina un retiro que ese doble ya tiene.
 * En cualquier otro ambiente no hay ningun bean que lo implemente y la ruta que lo usa responde como inexistente.
 */
public interface SimuladorDeDesembolso {

    /** El proveedor de prueba pasa a contestar ese final. Falso si no conoce la referencia o ya termino de otra manera. */
    boolean terminar(UUID referencia, boolean pagado);
}
