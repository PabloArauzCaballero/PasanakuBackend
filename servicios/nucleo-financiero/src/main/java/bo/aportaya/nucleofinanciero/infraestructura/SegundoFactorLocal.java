package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.puertos.SegundoFactor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * El doble de DESARROLLO del segundo factor: acepta cualquier evidencia no vacia. Solo existe en un perfil de prueba y con
 * {@code aportaya.mfa.doble-local=true} ({@link DobleDeSegundoFactor}); sin la bandera el bean es {@link
 * SegundoFactorStepUp}, que valida la evidencia de verdad tambien en {@code local}.
 *
 * <p>Se confina con una condicion y no con un {@code if}: en produccion no hay bean que un valor mal puesto pueda encender
 * (R-BIL-09).
 */
@Component
@Conditional(DobleDeSegundoFactor.class)
public class SegundoFactorLocal implements SegundoFactor {

    @Override
    public boolean verificado(UUID usuarioId, String factor) {
        // Se sigue pidiendo que el campo venga: un cliente que no lo manda no esta preparado para donde se exige.
        return factor != null && !factor.isBlank();
    }

    @Override
    public Optional<Evidencia> evidenciaPara(UUID usuarioId, String factor, LigaduraDeRetiro ligadura) {
        return verificado(usuarioId, factor) ? Optional.of(new Evidencia(Optional.empty())) : Optional.empty();
    }
}
