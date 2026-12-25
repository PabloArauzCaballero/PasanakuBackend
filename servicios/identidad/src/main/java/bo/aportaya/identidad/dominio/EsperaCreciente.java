package bo.aportaya.identidad.dominio;

import java.time.Duration;

/**
 * CU-04 §2a · cuanto se espera tras {@code fallos} seguidos desde el mismo lugar: nada hasta el tope, despues {@code primera},
 * y el doble con cada fallo mas, hasta {@code maxima}. Con los valores por omision, un mismo lugar prueba menos de 40 claves
 * por dia (NIST SP 800-63B-4 §3.2.2 pide no pasar de 100 seguidas).
 */
public record EsperaCreciente(int fallosSinEspera, Duration primera, Duration maxima) {

    public EsperaCreciente {
        if (fallosSinEspera < 1 || primera.isNegative() || primera.isZero() || maxima.compareTo(primera) < 0) {
            throw new IllegalArgumentException("La espera del ingreso necesita un tope de 1 o mas y plazos crecientes");
        }
    }

    public Duration tras(int fallos) {
        if (fallos < fallosSinEspera) {
            return Duration.ZERO;
        }
        int dobles = Math.min(fallos - fallosSinEspera, 20);
        Duration espera = primera.multipliedBy(1L << dobles);
        return espera.compareTo(maxima) > 0 ? maxima : espera;
    }
}
