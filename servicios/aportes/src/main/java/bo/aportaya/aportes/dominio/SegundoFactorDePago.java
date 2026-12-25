package bo.aportaya.aportes.dominio;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** La evidencia de segundo factor que firma {@code identidad} cuando la persona confirma UN acto. */
public interface SegundoFactorDePago {

    /**
     * @return la confirmacion; vacio ante cualquier duda: mal firmada, vencida, de otra persona, de otro acto o ligada a otra cosa
     */
    Optional<Confirmacion> confirmacion(UUID usuarioId, String evidencia, LigaduraDePago acto);

    /**
     * @param cuando cuando la persona lo confirmo
     * @param claveRecuperadaEn cuando recupero su clave, si todavia esta en la espera posterior; vacio fuera de ella
     */
    record Confirmacion(Instant cuando, Optional<Instant> claveRecuperadaEn) {}
}
