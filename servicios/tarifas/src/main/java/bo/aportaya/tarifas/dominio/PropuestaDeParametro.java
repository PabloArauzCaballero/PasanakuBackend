package bo.aportaya.tarifas.dominio;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * CU-132 · Si un valor propuesto es coherente con su parametro del catalogo. Puro.
 *
 * <p>La base lo vuelve a exigir (R-TAR-15); aca se contesta antes, con un motivo que la persona entiende, en vez de
 * un error de la base. Ninguna regla inventa un valor: solo dice si el que se propone encaja.
 */
public final class PropuestaDeParametro {

    private static final BigDecimal TASA_MAXIMA_DEL_RECARGO = new BigDecimal("3");
    private static final BigDecimal CIEN = new BigDecimal("100");

    private PropuestaDeParametro() {}

    /** El parametro del catalogo: unidad vacia mientras no este decidida (DECISION_REQUIRED). */
    public record Catalogo(String codigo, Optional<String> unidad, boolean porNivel) {}

    /** El motivo por el que la propuesta no encaja, o vacio si encaja. */
    public static Optional<String> incoherencia(
            Catalogo parametro, Optional<String> nivel, BigDecimal valor, Optional<String> moneda) {
        if (valor == null || valor.signum() < 0) {
            return Optional.of("El valor de un parametro financiero no puede ser negativo.");
        }
        if (parametro.porNivel() != nivel.isPresent()) {
            return Optional.of(
                    parametro.porNivel()
                            ? "Este parametro va por nivel de puntualidad: indica el nivel."
                            : "Este parametro no va por nivel: no indiques un nivel.");
        }
        // D34 (R-GRP-22): la misma cota que sostiene la base, dicha antes con un motivo que la persona entiende.
        if ("TASA_DE_RECARGO".equals(parametro.codigo()) && valor.compareTo(TASA_MAXIMA_DEL_RECARGO) > 0) {
            return Optional.of("La tasa del recargo por mora no puede pasar de 3 % mensual (Codigo Civil, art. 409).");
        }
        if ("TOPE_DEL_RECARGO".equals(parametro.codigo()) && valor.compareTo(CIEN) > 0) {
            return Optional.of("El tope del recargo no puede pasar de la cuota: 100 % (Codigo Civil, art. 534).");
        }
        boolean esMonto = parametro.unidad().map("MONTO"::equals).orElse(false);
        if (esMonto != moneda.isPresent()) {
            return Optional.of(
                    esMonto ? "Este parametro es un monto: indica la moneda." : "Solo un monto lleva moneda.");
        }
        return Optional.empty();
    }

    /** Sin unidad decidida no se aprueba un valor (R-TAR-15). */
    public static boolean aprobable(Catalogo parametro) {
        return parametro.unidad().isPresent();
    }
}
