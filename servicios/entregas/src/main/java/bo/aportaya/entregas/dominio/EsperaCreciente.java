package bo.aportaya.entregas.dominio;

import java.time.Duration;

/**
 * Cuanto se espera entre dos intentos de una entrega automatica que fallo por algo que puede pasar: el doble cada vez,
 * hasta {@code maxima}. Desde {@code intentosEnSilencio} la tiene que ver una persona, pero se sigue probando.
 */
public record EsperaCreciente(Duration primera, Duration maxima, int intentosEnSilencio) {

    public EsperaCreciente {
        if (primera.isNegative() || primera.isZero() || maxima.compareTo(primera) < 0 || intentosEnSilencio < 1) {
            throw new IllegalArgumentException("espera entre intentos de la entrega automatica mal configurada");
        }
    }

    /** La espera despues del intento fallido numero {@code intento} (el primero es 1). */
    public Duration tras(int intento) {
        var espera = primera;
        for (int i = 1; i < intento && espera.compareTo(maxima) < 0; i++) {
            espera = espera.multipliedBy(2);
        }
        return espera.compareTo(maxima) > 0 ? maxima : espera;
    }

    public boolean aLaVista(int intento) {
        return intento >= intentosEnSilencio;
    }
}
