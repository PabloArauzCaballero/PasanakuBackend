package bo.aportaya.entregas.dominio.puertos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * La evidencia step-up que emite {@code identidad} (JWT, {@code docs/auditoria-produccion/contratos/step-up-jwt.md}),
 * validada SIN efectos: firma, vencimiento, emisor, audiencia, sujeto, proposito y nivel, y ATADA a lo que se firma
 * (R10-03): el acto, el recurso y el monto que el segundo factor confirmo tienen que ser los del pedido.
 *
 * <p>El consumo del {@code jti} (un solo uso) NO vive aca: lo hace quien actua, dentro de la transaccion del acto y
 * con el contexto de sesion ya fijado (defecto #555/#556 de identidad). Si el acto revierte, la evidencia no se gasto.
 */
public interface EvidenciaDeStepUp {

    /** Una evidencia que paso todas las comprobaciones sin efecto. */
    record Valida(UUID jti, OffsetDateTime venceEn) {}

    /**
     * Lo que la evidencia tiene que confirmar (R10-03, contrato step-up v2): el acto, el recurso sobre el que se actua y
     * el monto con su moneda. Sin esto, un segundo factor confirmaba "alguien puede firmar", no "esto se firma".
     * {@code monto} y {@code moneda} nulos: un acto sin plata (P-25, verificar una cuenta destino).
     */
    record Atadura(String acto, UUID recurso, BigDecimal monto, String moneda) {}

    /**
     * Vacio ante cualquier duda: firma ajena, vencida, de otro usuario, otro proposito, otra audiencia, u otro acto,
     * recurso o monto que los esperados.
     */
    Optional<Valida> validar(UUID actorId, String evidencia, Atadura esperada);
}
