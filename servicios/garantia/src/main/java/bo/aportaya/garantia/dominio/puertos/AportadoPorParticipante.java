package bo.aportaya.garantia.dominio.puertos;

import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Lo que aporto cada participante al grupo, dicho por {@code aportes}. Vacio = no se pudo saber. */
@FunctionalInterface
public interface AportadoPorParticipante {

    Optional<Map<UUID, BigDecimal>> delGrupo(UUID grupoId, Moneda moneda);
}
