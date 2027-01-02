package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * CU-174 · lo que la titular de una orden necesita saber cuando el banco le cobro y el saldo todavia no lo muestra. Sale de lo
 * registrado como recarga sin acreditar; no decide nada ni muda el estado de la orden. Puro.
 */
public record CobroRecibido(Estado estado, Dinero monto) {

    public enum Estado {
        /** El banco cobro y una persona lo esta revisando: no hay que pagar de nuevo. */
        EN_REVISION,
        /** Se reviso y ya esta en el saldo. */
        ACREDITADO,
        /** Se reviso y el banco no lo habia cobrado: no se sumo nada. */
        NO_COBRADO
    }

    private static final String PENDIENTE = "PENDIENTE";
    private static final String ACREDITADA = "ACREDITADA";
    private static final String REVERSADA = "REVERSADA";

    /**
     * Que decir, segun lo registrado y el estado de la orden:
     *
     * <ul>
     *   <li>algo pendiente: en revision, cualquiera sea la orden;
     *   <li>si no, algo acreditado: acreditado, aunque otro cobro se haya anulado despues (la plata esta en el saldo);
     *   <li>si no, «no cobrado» solo si la orden no entro: con la orden acreditada seria mentir e invitar a pagar.
     * </ul>
     *
     * Con la orden reversada lo resuelto no se cuenta: la pantalla de la orden dice lo que paso.
     */
    public static Optional<CobroRecibido> de(
            List<RecargaSinAcreditar> registradas, String estadoDeLaOrden, Moneda monedaDeLaOrden) {
        var pendientes = conEstado(registradas, PENDIENTE);
        if (!pendientes.isEmpty()) {
            return Optional.of(new CobroRecibido(Estado.EN_REVISION, sumar(pendientes, monedaDeLaOrden)));
        }
        if (REVERSADA.equals(estadoDeLaOrden)) {
            return Optional.empty();
        }
        var acreditadas = conEstado(registradas, ACREDITADA);
        if (!acreditadas.isEmpty()) {
            return Optional.of(new CobroRecibido(Estado.ACREDITADO, sumar(acreditadas, monedaDeLaOrden)));
        }
        if (registradas.isEmpty() || ACREDITADA.equals(estadoDeLaOrden)) {
            return Optional.empty();
        }
        return Optional.of(new CobroRecibido(Estado.NO_COBRADO, sumar(registradas, monedaDeLaOrden)));
    }

    private static List<RecargaSinAcreditar> conEstado(List<RecargaSinAcreditar> registradas, String estado) {
        return registradas.stream().filter(r -> estado.equals(r.estado())).toList();
    }

    /** Nunca entre monedas: la de la orden si alguno llego en ella; si no, la del cobro mas reciente. */
    private static Dinero sumar(List<RecargaSinAcreditar> cobros, Moneda deLaOrden) {
        var ultimo = cobros.stream()
                .max(Comparator.comparing(RecargaSinAcreditar::recibidaEn).thenComparing(RecargaSinAcreditar::id))
                .orElseThrow();
        Moneda moneda = cobros.stream().anyMatch(r -> r.monto().moneda() == deLaOrden)
                ? deLaOrden
                : ultimo.monto().moneda();
        return cobros.stream()
                .map(RecargaSinAcreditar::monto)
                .filter(m -> m.moneda() == moneda)
                .reduce(Dinero::mas)
                .orElseThrow();
    }
}
