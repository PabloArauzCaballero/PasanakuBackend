package bo.aportaya.identidad.dominio.puertos;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Quien tiene HOY la identidad aprobada y vigente, segun {@code kyc}, que es el dueno del expediente. Se pregunta por el
 * contrato y siempre FUERA de una transaccion de identidad. Quien no vuelve en la respuesta no esta aprobado.
 */
public interface AprobadasEnKyc {

    /** El tope de personas por consulta, el mismo {@code maxItems} de {@code kyc.yaml}. */
    int POR_CONSULTA = 100;

    List<Aprobada> aprobadasVigentes(Collection<UUID> usuarioIds);

    record Aprobada(UUID usuarioId, UUID verificacionId, String nivelKyc, UUID revisadaPor) {}
}
