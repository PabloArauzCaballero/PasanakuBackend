package bo.aportaya.nucleofinanciero.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/** CU-230 · lo que dio el control y los casos, como lo leen el servicio y la web. */
public final class DiferenciasContables {

    private DiferenciasContables() {}

    public record Control(UUID id, OffsetDateTime corridoEn, int comparaciones, int distintas, int sinDato) {}

    public record Comparado(
            String comparacion,
            String clave,
            String moneda,
            BigDecimal segunLibro,
            Optional<BigDecimal> segunOrigen,
            Optional<LocalDate> fechaDelOrigen,
            String resultado,
            boolean confirmada) {}

    public record Caso(
            UUID id,
            String comparacion,
            String clave,
            String moneda,
            BigDecimal diferenciaAlAbrir,
            String estado,
            OffsetDateTime abiertoEn,
            Optional<UUID> explicadoPor) {}

    public record Paso(
            UUID casoId, String paso, Optional<UUID> hechoPor, Optional<String> nota, OffsetDateTime ocurridoEn) {}

    /** Desde donde seguir la lista. */
    public record Desde(OffsetDateTime abiertoEn, UUID id) {}
}
