package bo.aportaya.entregas.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Cuanto del pozo de un periodo es caja confirmada, segun {@code aportes}.
 *
 * <p>Antes de esto el monto «recaudado» de una liquidacion lo mandaba quien la pedia. Ahora lo
 * afirma el dueño del dato (invariante 11), preguntado FUERA de la transaccion (invariante 6).
 * Vacio significa que {@code aportes} no respondio: quien pregunta no avanza.
 */
public interface RecaudoDelPozo {

    record Recaudo(
            UUID periodoId,
            UUID grupoId,
            OffsetDateTime corteEn,
            Dinero pozo,
            Dinero confirmado,
            Dinero cubiertoMutual) {

        public Dinero faltante() {
            return pozo.menos(confirmado).menos(cubiertoMutual);
        }
    }

    /**
     * Vacio si {@code aportes} no respondio (red, 5xx, circuito abierto, cualquier 4xx que no sea el de abajo).
     *
     * @throws PeriodoSinObligaciones si {@code aportes} respondio que el periodo no tiene obligaciones (AP-CU21-05):
     *     es una respuesta, no una caida, y reintentar no la cambia (B1, EJEC10)
     */
    Optional<Recaudo> consultar(UUID periodoId);

    /** {@code aportes} afirma que el periodo no tiene obligaciones de aporte: no hay pozo que fondear. */
    final class PeriodoSinObligaciones extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public PeriodoSinObligaciones(UUID periodoId) {
            super("El periodo " + periodoId + " no tiene obligaciones de aporte");
        }
    }
}
