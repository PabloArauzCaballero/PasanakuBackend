package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Las operaciones confirmadas, preguntadas a su dueno ({@code nucleo-financiero}) por contrato (regla 98.1.1). */
public interface OperacionesDelLibro {

    /** Vacio si el libro no tiene esa operacion. Lanza {@link LibroNoDisponible} si no se pudo saber. */
    Optional<Operacion> ver(UUID transaccionId);

    /** Las que siguen a {@code secuencia}, en orden. Lanza {@link LibroNoDisponible} si no se pudo saber. */
    List<Operacion> despuesDe(long secuencia, int limite);

    /** Todas las de las cuentas de esa persona desde ese instante, en el orden del libro. */
    List<Operacion> deLaPersona(UUID titularId, OffsetDateTime desde);

    record Operacion(
            UUID transaccionId,
            long secuencia,
            String tipo,
            Optional<UUID> titularId,
            BigDecimal monto,
            String moneda,
            OffsetDateTime ocurridaEn) {}

    /** No se pudo preguntar. Nunca se interpreta como «no hay operaciones»: se reintenta. */
    final class LibroNoDisponible extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public LibroNoDisponible(String motivo) {
            super("No se pudo leer el libro de operaciones: " + motivo);
        }
    }
}
