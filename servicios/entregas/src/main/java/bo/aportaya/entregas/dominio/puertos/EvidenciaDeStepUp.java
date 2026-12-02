package bo.aportaya.entregas.dominio.puertos;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * La evidencia step-up que emite {@code identidad} (JWT, {@code docs/auditoria-produccion/contratos/step-up-jwt.md}),
 * validada SIN efectos: firma, vencimiento, emisor, audiencia, sujeto, proposito y nivel.
 *
 * <p>El consumo del {@code jti} (un solo uso) NO vive aca: lo hace quien actua, dentro de la transaccion del acto y
 * con el contexto de sesion ya fijado (defecto #555/#556 de identidad). Si el acto revierte, la evidencia no se gasto.
 */
public interface EvidenciaDeStepUp {

    /** Una evidencia que paso todas las comprobaciones sin efecto. */
    record Valida(UUID jti, OffsetDateTime venceEn) {}

    /** Vacio ante cualquier duda: firma ajena, vencida, de otro usuario, otro proposito u otra audiencia. */
    Optional<Valida> validar(UUID actorId, String evidencia);
}
