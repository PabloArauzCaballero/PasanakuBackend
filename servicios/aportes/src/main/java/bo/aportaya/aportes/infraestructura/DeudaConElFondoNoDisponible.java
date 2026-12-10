package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.aplicacion.DeudaConElFondo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Adaptador por omision de {@link DeudaConElFondo} hasta que {@code garantia} exponga la deuda: responde vacio y quien
 * pregunta falla cerrado. Reemplazo DECLARADO (regla 65), no la integracion real.
 */
@Component
public class DeudaConElFondoNoDisponible implements DeudaConElFondo {

    @Override
    public Optional<Dinero> deudaConElFondo(UUID participanteId, Moneda moneda) {
        return Optional.empty();
    }
}
