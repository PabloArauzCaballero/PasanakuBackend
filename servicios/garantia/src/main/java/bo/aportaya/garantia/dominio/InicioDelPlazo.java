package bo.aportaya.garantia.dominio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Desde cuando corre un plazo del expediente (R-GAR-21): la fecha MAS TARDIA entre la del aviso guardado y la de su registro
 * en {@code garantia}. Un mensaje que llega diez dias tarde no le descuenta a la persona dias que nadie le mostro.
 *
 * <p>Vacio si la fecha es imposible: anterior al hecho que se avisa (la apertura o el rechazo) o futura. Esa constancia no
 * cuenta, porque no se podria corregir despues: la tabla es append-only.
 */
public final class InicioDelPlazo {

    /** Lo que pueden diferir los relojes de dos servicios. */
    public static final Duration TOLERANCIA = Duration.ofMinutes(1);

    private InicioDelPlazo() {}

    public static Optional<OffsetDateTime> desde(
            OffsetDateTime guardadoEn, OffsetDateTime hecho, OffsetDateTime ahora) {
        if (guardadoEn.isBefore(hecho.minus(TOLERANCIA)) || guardadoEn.isAfter(ahora.plus(TOLERANCIA))) {
            return Optional.empty();
        }
        return Optional.of(guardadoEn.isAfter(ahora) ? guardadoEn : ahora);
    }
}
