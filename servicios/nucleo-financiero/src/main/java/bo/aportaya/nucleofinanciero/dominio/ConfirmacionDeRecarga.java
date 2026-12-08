package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que el banco contesta cuando se le pregunta por una recarga. Se construye ya validada: un estado
 * desconocido, o un PAGADO sin monto ni fecha, no existe como valor y por tanto nunca llega a acreditar.
 */
public record ConfirmacionDeRecarga(
        UUID referencia,
        EstadoEnBanco estado,
        Optional<Dinero> monto,
        Optional<UUID> transaccionBanco,
        Optional<OffsetDateTime> pagadoEn,
        Optional<String> motivo) {

    public enum EstadoEnBanco {
        PENDIENTE,
        PAGADO,
        RECHAZADO;

        /** Traduce el texto del banco; lo que no se reconoce se rechaza, no se interpreta. */
        public static EstadoEnBanco de(String texto) {
            if (texto == null) {
                throw new IllegalArgumentException("El banco no informo estado.");
            }
            return switch (texto.trim().toUpperCase(java.util.Locale.ROOT)) {
                case "PENDIENTE" -> PENDIENTE;
                case "PAGADO", "CONFIRMADO" -> PAGADO;
                case "RECHAZADO" -> RECHAZADO;
                default -> throw new IllegalArgumentException("Estado del banco desconocido.");
            };
        }
    }

    public ConfirmacionDeRecarga {
        Objects.requireNonNull(referencia, "referencia");
        Objects.requireNonNull(estado, "estado");
        if (estado == EstadoEnBanco.PAGADO && (monto.isEmpty() || transaccionBanco.isEmpty() || pagadoEn.isEmpty())) {
            throw new IllegalArgumentException("Un pago confirmado trae monto, transaccion y fecha.");
        }
    }

    public static ConfirmacionDeRecarga pendiente(UUID referencia) {
        return new ConfirmacionDeRecarga(
                referencia,
                EstadoEnBanco.PENDIENTE,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }

    public static ConfirmacionDeRecarga pagado(
            UUID referencia, Dinero monto, UUID transaccionBanco, OffsetDateTime pagadoEn) {
        return new ConfirmacionDeRecarga(
                referencia,
                EstadoEnBanco.PAGADO,
                Optional.of(monto),
                Optional.of(transaccionBanco),
                Optional.of(pagadoEn),
                Optional.empty());
    }

    public static ConfirmacionDeRecarga rechazado(UUID referencia, String motivo) {
        return new ConfirmacionDeRecarga(
                referencia,
                EstadoEnBanco.RECHAZADO,
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.ofNullable(motivo));
    }
}
