package bo.aportaya.publicidad.aplicacion;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cuanto espera una compra a medias antes de probar de nuevo. Si fallo porque otro servicio no responde, siempre lo mismo: en
 * cuanto vuelve, se termina. Si fallo por algo que nadie esperaba, el doble cada vez hasta un tope. No se abandona nunca,
 * porque hay plata apartada; cada tantos intentos se avisa como error, y pasado {@code avisarTras} cuenta como trabada.
 */
@Component
public class EsperaDeReintentos {

    private static final int DUPLICACIONES_UTILES = 20;

    private final Duration primera;
    private final Duration tope;
    private final int avisarDesde;
    private final Duration avisarTras;
    private final Duration consultarTras;

    public EsperaDeReintentos(
            @Value("${aportaya.publicidad.entrega.reintento-antiguedad}") Duration primera,
            @Value("${aportaya.publicidad.entrega.reintento-espera-maxima}") Duration tope,
            @Value("${aportaya.publicidad.entrega.reintento-avisar-desde}") int avisarDesde,
            @Value("${aportaya.publicidad.entrega.reintento-avisar-tras}") Duration avisarTras,
            @Value("${aportaya.publicidad.entrega.consultar-tras}") Duration consultarTras) {
        if (primera.isNegative()
                || primera.isZero()
                || tope.compareTo(primera) < 0
                || avisarDesde < 1
                || avisarTras.isNegative()
                || consultarTras.isNegative()
                || consultarTras.isZero()) {
            throw new IllegalStateException("aportaya.publicidad.entrega: la espera entre reintentos no es valida");
        }
        this.primera = primera;
        this.tope = tope;
        this.avisarDesde = avisarDesde;
        this.avisarTras = avisarTras;
        this.consultarTras = consultarTras;
    }

    Duration primera() {
        return primera;
    }

    /** Despues de {@code fallidos} intentos (1 o mas), el ultimo por {@code fallo}. */
    Duration despuesDe(int fallidos, RuntimeException fallo) {
        if (fallo instanceof CU139ComprarAAliado.BilleteraNoDisponible) {
            return primera;
        }
        Duration espera = primera.multipliedBy(1L << Math.min(fallidos - 1, DUPLICACIONES_UTILES));
        return espera.compareTo(tope) > 0 ? tope : espera;
    }

    int avisarDesde() {
        return avisarDesde;
    }

    boolean hayQueAvisar(int fallidos) {
        return fallidos % avisarDesde == 0;
    }

    /** Cuanto se le deja a la persona para reintentar una compra sin respuesta antes de preguntarle a nucleo. */
    Duration consultarTras() {
        return consultarTras;
    }

    Duration avisarTras() {
        return avisarTras;
    }
}
