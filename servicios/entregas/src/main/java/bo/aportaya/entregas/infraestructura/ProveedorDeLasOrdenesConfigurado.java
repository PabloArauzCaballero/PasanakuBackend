package bo.aportaya.entregas.infraestructura;

import bo.aportaya.entregas.dominio.puertos.ProveedorDeLasOrdenes;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * El adaptador PROVISORIO de {@link ProveedorDeLasOrdenes}: un solo proveedor para todas las ordenes automaticas, por
 * configuracion. Se reemplaza cuando Pablo decida (DECISION_REQUIRED). Encendida la entrega automatica sin un
 * identificador valido, el proceso NO levanta (regla 90.3.4).
 */
@Component
@ConditionalOnProperty(name = "aportaya.entrega-automatica.habilitada", havingValue = "true")
public class ProveedorDeLasOrdenesConfigurado implements ProveedorDeLasOrdenes {

    private final UUID proveedor;

    public ProveedorDeLasOrdenesConfigurado(
            @Value("${aportaya.entrega-automatica.proveedor-desembolso-id:}") String proveedor) {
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
        return Optional.of(proveedor);
    }
}
