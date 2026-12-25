package bo.aportaya.notificaciones.dominio.puertos;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * La evidencia de segundo factor que firma {@code identidad} (step-up v2), validada SIN efectos y atada al acto y al
 * recurso. Mismo puerto que el de {@code entregas}; acá ningún acto lleva monto.
 */
public interface EvidenciaDeStepUp {

    record Valida(UUID jti, OffsetDateTime venceEn) {}

    /** Vacío ante cualquier duda: firma ajena, vencida, de otra persona, de otro servicio, otro acto u otro recurso. */
    Optional<Valida> validar(UUID actorId, String evidencia, String acto, UUID recurso);
}
