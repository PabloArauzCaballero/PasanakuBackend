package bo.aportaya.entregas.dominio.puertos;

import java.util.Optional;
import java.util.UUID;

/**
 * H3.S2.M1 · a que proveedor de pago se le encarga la orden de desembolso que el sistema emite solo, sin que una
 * persona lo elija en pantalla.
 *
 * <p><b>DECISION_REQUIRED</b> (Pablo): que proveedor paga cada metodo no lo fija ninguna fuente (D30: beta con pagos
 * simulados). El adaptador provisorio es un proveedor unico por configuracion ({@code ProveedorDeLasOrdenesConfigurado}).
 * El proveedor es una fila de {@code aportes.proveedor_pago}: aca solo se referencia su identificador.
 *
 * <p>Contrato: el proveedor del metodo, o vacio si todavia no hay uno elegido. Vacio NO emite: la orden espera.
 */
public interface ProveedorDeLasOrdenes {

    Optional<UUID> para(String metodoDeDesembolso);
}
