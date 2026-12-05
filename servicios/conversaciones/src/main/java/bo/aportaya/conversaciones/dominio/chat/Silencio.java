package bo.aportaya.conversaciones.dominio.chat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

/**
 * Las duraciones de silencio del contrato 0.1.0 (CU-156). {@code SIEMPRE} se guarda como el ultimo instante
 * representable que se elige aca, no como {@code infinity}: el tipo de fecha de Java no lo admite.
 */
public enum Silencio {
    NINGUNO(null),
    OCHO_HORAS(Duration.ofHours(8)),
    UNA_SEMANA(Duration.ofDays(7)),
    SIEMPRE(null);

    /** El «para siempre» de {@code silenciada_hasta}. */
    public static final OffsetDateTime NUNCA_VENCE = OffsetDateTime.of(9999, 12, 31, 0, 0, 0, 0, ZoneOffset.UTC);

    private final Duration duracion;

    Silencio(Duration duracion) {
        this.duracion = duracion;
    }

    /** Hasta cuando queda silenciada si se elige ahora; vacio para NINGUNO. */
    public Optional<OffsetDateTime> hasta(OffsetDateTime ahora) {
        return switch (this) {
            case NINGUNO -> Optional.empty();
            case SIEMPRE -> Optional.of(NUNCA_VENCE);
            default -> Optional.of(ahora.plus(duracion));
        };
    }

    /** Como se lee una fila: vencida o ausente es NINGUNO. La duracion original no se guarda (ni hace falta). */
    public static Silencio deLaFila(OffsetDateTime silenciadaHasta, OffsetDateTime ahora) {
        if (silenciadaHasta == null || !silenciadaHasta.isAfter(ahora)) {
            return NINGUNO;
        }
        if (!silenciadaHasta.isBefore(NUNCA_VENCE)) {
            return SIEMPRE;
        }
        return silenciadaHasta.isAfter(ahora.plus(OCHO_HORAS.duracion)) ? UNA_SEMANA : OCHO_HORAS;
    }

    public static Silencio de(String valor) {
        try {
            return valueOf(valor);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ErroresDelChat.silencioInvalido();
        }
    }
}
