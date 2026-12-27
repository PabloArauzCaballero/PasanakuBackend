package bo.aportaya.auditoria.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** El umbral que una persona puso sobre un indicador (D4): uno por persona e indicador. Puro. */
public record Umbral(
        UUID id,
        UUID personaId,
        String codigo,
        String unidad,
        Sentido sentido,
        BigDecimal valor,
        boolean activo,
        Optional<Emitido> ultimoAviso) {

    public enum Sentido {
        SOBRE,
        BAJO
    }

    /** El ultimo aviso que salio: que dia y por el valor de que periodo. */
    public record Emitido(LocalDate dia, String periodo) {}

    /** Cruzado es estrictamente mas alla: un valor igual al umbral no avisa. */
    public boolean cruza(BigDecimal medido) {
        int lado = medido.compareTo(valor);
        return sentido == Sentido.SOBRE ? lado > 0 : lado < 0;
    }
}
