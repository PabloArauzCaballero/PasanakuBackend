package bo.aportaya.aportes.infraestructura;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * El pago automatico apagado ({@code aportaya.aportes.pago-automatico.habilitado}, por omision): no se puede encender y no
 * cobra nada. Se habilita cuando {@code grupos} publica {@code consultarTitularParaCobro}.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.aportes.pago-automatico.habilitado",
        havingValue = "false",
        matchIfMissing = true)
public class DatosAjenosNoDisponibles implements DatosAjenosDelPagoAutomatico {

    @Override
    public boolean conectado() {
        return false;
    }

    @Override
    public Optional<Titular> titular(UUID participanteId, UUID periodoId) {
        return Optional.empty();
    }
}
