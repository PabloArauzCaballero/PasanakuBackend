package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.ProveedorDeLasOrdenes;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * El adaptador PROVISORIO de {@link ProveedorDeLasOrdenes}: un solo proveedor para todas las ordenes automaticas, por
 * configuracion. Se reemplaza cuando Pablo decida (DECISION_REQUIRED). Encendida la entrega automatica sin un
 * identificador valido, el proceso NO levanta (regla 90.3.4).
 *
 * <p>Sin banco que conteste (el simulado es el unico que hay, D35) no hay proveedor: la orden no se emite y el turno
 * espera ({@code ESPERA_PROVEEDOR}), en vez de quedar enviada sin respuesta.
 */
@Component
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class ProveedorDeLasOrdenesConfigurado implements ProveedorDeLasOrdenes {

    private static final Logger BITACORA = LoggerFactory.getLogger(ProveedorDeLasOrdenesConfigurado.class);

    private final UUID proveedor;
    private final boolean hayBanco;

    public ProveedorDeLasOrdenesConfigurado(
            @Value("${aportaya.entrega-automatica.proveedor-desembolso-id:}") String proveedor,
            ObjectProvider<AchInterbancariaSimulada> banco) {
        this.hayBanco = banco.stream().findAny().isPresent();
        if (!hayBanco) {
            BITACORA.warn("entrega automatica encendida sin banco que conteste (hacen falta ACH_SIMULADO y"
                    + " PROVEEDOR_DESEMBOLSO encendidos): no se emiten ordenes de desembolso, los turnos esperan");
        }
        try {
            this.proveedor = UUID.fromString(proveedor);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                    "aportaya.entrega-automatica.proveedor-desembolso-id tiene que ser el UUID de un proveedor de pago"
                            + " cuando la entrega automatica esta encendida (DECISION_REQUIRED)",
                    e);
        }
    }

    @Override
    public Optional<UUID> para(String metodoDeDesembolso) {
        return hayBanco ? Optional.of(proveedor) : Optional.empty();
    }
}
