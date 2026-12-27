package bo.aportaya.aportes.aplicacion;

import java.util.Optional;
import java.util.UUID;

/**
 * Lo que el pago automatico de la cuota necesita de {@code grupos} y este servicio no puede leer (regla 98.1.1): quien es HOY
 * la persona de esa participacion y si el periodo admite el pago. El saldo no se pregunta: lo decide
 * {@code nucleo-financiero} al debitar.
 */
public interface DatosAjenosDelPagoAutomatico {

    record Titular(UUID usuarioId, boolean periodoAbierto, Optional<HechosDeGrupos.Rotulo> rotulo) {

        /** {@code grupos} contesto que ahi no hay a quien cobrarle: la persona se retiro o fue removida. No es una falla. */
        public static final Titular NADIE = new Titular(null, false, Optional.empty());
    }

    /**
     * {@code false} si no hay nadie del otro lado: ninguna cuota se cobraria nunca. Entonces no se deja encender, y lo
     * encendido se apaga avisando ({@link ApagarPagosAutomaticos}).
     */
    boolean conectado();

    /** Vacio si {@code grupos} no contesto o no se entendio: esa cuota no se cobra con un dato que no se pudo confirmar. */
    Optional<Titular> titular(UUID participanteId, UUID periodoId);
}
