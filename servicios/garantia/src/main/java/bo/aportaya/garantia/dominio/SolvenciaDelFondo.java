package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;

/**
 * F3.S3.M7 · la solvencia del fondo de un grupo: su saldo (del mayor) frente al umbral (parametro, D32). Pura y sin
 * estado.
 *
 * <ul>
 *   <li>{@code saldo >= umbral} → {@link Estado#SOLVENTE} (el borde exacto es solvente: la alerta es por BAJAR del umbral).
 *   <li>{@code saldo < umbral} → {@link Estado#EN_ALERTA}, con lo que falta para el umbral.
 *   <li>Sin saldo (el mayor no respondio) → {@link Estado#NO_VERIFICABLE}: no se afirma solvencia que no se midio.
 * </ul>
 *
 * <p>Saldo y umbral en monedas distintas es un error del dominio (regla 91.1.2): no se convierte aca.
 */
public record SolvenciaDelFondo(Estado estado, Optional<Dinero> saldo, Dinero umbral, Optional<Dinero> faltante) {

    public enum Estado {
        SOLVENTE,
        EN_ALERTA,
        NO_VERIFICABLE
    }

    public static SolvenciaDelFondo evaluar(Optional<Dinero> saldo, Dinero umbral) {
        if (saldo.isEmpty()) {
            return new SolvenciaDelFondo(Estado.NO_VERIFICABLE, Optional.empty(), umbral, Optional.empty());
        }
        Dinero s = saldo.get();
        if (!s.moneda().equals(umbral.moneda())) {
            throw new IllegalArgumentException("El saldo y el umbral de solvencia estan en monedas distintas.");
        }
        if (s.esNegativo()) {
            throw new IllegalArgumentException("El saldo de un fondo no puede ser negativo (regla 91.2.2).");
        }
        if (umbral.esMayorQue(s)) {
            return new SolvenciaDelFondo(Estado.EN_ALERTA, saldo, umbral, Optional.of(umbral.menos(s)));
        }
        return new SolvenciaDelFondo(Estado.SOLVENTE, saldo, umbral, Optional.empty());
    }

    public boolean hayAlerta() {
        return estado == Estado.EN_ALERTA;
    }
}
