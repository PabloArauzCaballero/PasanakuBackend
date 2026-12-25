package bo.aportaya.nucleofinanciero.aplicacion;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * La {@code Idempotency-Key} con la que se cotiza en {@code tarifas} la comision de una operacion. El contrato de {@code
 * tarifas} la declara {@code format: uuid} y responde 400 (AP-VAL-02) a cualquier otra cosa: con {@code "comision-<id>"}
 * ningun pago a un aliado se completaba. Nace del id de la operacion (UUID v3, RFC 9562 §5.3), asi que el reintento
 * manda la misma y recibe la misma cotizacion.
 */
final class ClaveDeComision {

    private ClaveDeComision() {}

    static String de(UUID operacionId) {
        return UUID.nameUUIDFromBytes(("comision:" + operacionId).getBytes(StandardCharsets.UTF_8))
                .toString();
    }
}
