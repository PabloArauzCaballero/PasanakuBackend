package bo.aportaya.aportes.dominio;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** La evidencia de segundo factor que firma {@code identidad} cuando la persona confirma UN acto. */
public interface SegundoFactorDePago {

    /**
     * @return cuando la persona lo confirmo; vacio ante cualquier duda: mal firmada, vencida, de otra persona, de otro acto o
     *     ligada a otra cosa
     */
    Optional<Instant> confirmadoEn(UUID usuarioId, String evidencia, LigaduraDePago acto);
}
