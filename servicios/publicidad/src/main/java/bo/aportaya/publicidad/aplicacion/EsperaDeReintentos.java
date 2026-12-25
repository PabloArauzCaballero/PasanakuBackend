package bo.aportaya.publicidad.aplicacion;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cuanto espera una compra a medias antes de probar de nuevo: el doble cada vez, hasta un tope. No se abandona nunca,
 * porque hay plata apartada; a partir de cierto numero de intentos se avisa como error para que alguien la mire.
 */
@Component
public class EsperaDeReintentos {

    private static final int DUPLICACIONES_UTILES = 20;

    private final Duration primera;
    private final Duration tope;
    private final int avisarDesde;

    public EsperaDeReintentos(
            @Value("${aportaya.publicidad.entrega.reintento-antiguedad}") Duration primera,
            @Value("${aportaya.publicidad.entrega.reintento-espera-maxima}") Duration tope,
            @Value("${aportaya.publicidad.entrega.reintento-avisar-desde}") int avisarDesde) {
        if (primera.isNegative() || primera.isZero() || tope.compareTo(primera) < 0 || avisarDesde < 1) {
            throw new IllegalStateException("aportaya.publicidad.entrega: la espera entre reintentos no es valida");
        }
        this.primera = primera;
        this.tope = tope;
        this.avisarDesde = avisarDesde;
    }

    Duration primera() {
        return primera;
    }

    /** Despues de {@code fallidos} intentos (1 o mas). */
    Duration despuesDe(int fallidos) {
        Duration espera = primera.multipliedBy(1L << Math.min(fallidos - 1, DUPLICACIONES_UTILES));
        return espera.compareTo(tope) > 0 ? tope : espera;
    }

    int avisarDesde() {
        return avisarDesde;
    }

    boolean hayQueAvisar(int fallidos) {
        return fallidos >= avisarDesde;
    }
}
