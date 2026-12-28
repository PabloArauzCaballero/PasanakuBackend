package bo.aportaya.identidad.dominio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** Pedido de reunir por un plazo corto un rol que completa un par que admite excepcion (ADR-095, H1.S2.M4). */
public record ExcepcionDeSegregacion(
        UUID id,
        UUID usuarioId,
        UUID rolId,
        String rolCodigo,
        Optional<String> usuarioNombre,
        Optional<String> pedidaPorNombre,
        String motivo,
        String estado,
        UUID pedidaPor,
        OffsetDateTime pedidaEn,
        OffsetDateTime venceEn,
        Optional<UUID> resueltaPor,
        Optional<OffsetDateTime> resueltaEn) {

    /** Valor provisorio (D-4): lo confirma el dueño. La base tiene el mismo tope. */
    public static final Duration PLAZO_MAXIMO = Duration.ofHours(24);

    public static final String PENDIENTE = "PENDIENTE";

    public static boolean plazoValido(OffsetDateTime venceEn, OffsetDateTime ahora) {
        return venceEn.isAfter(ahora) && !venceEn.isAfter(ahora.plus(PLAZO_MAXIMO));
    }

    public boolean sePuedeResolver(OffsetDateTime ahora) {
        return PENDIENTE.equals(estado) && venceEn.isAfter(ahora);
    }
}
