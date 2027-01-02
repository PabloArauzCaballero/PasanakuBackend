package bo.aportaya.nucleofinanciero.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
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

    /** Lo que sigue pendiente manda sobre lo resuelto; si no hay nada pendiente, la ultima resolucion. */
    public static Optional<CobroRecibido> de(List<RecargaSinAcreditar> registradas) {
        var pendientes = registradas.stream()
                .filter(r -> PENDIENTE.equals(r.estado()))
                .map(RecargaSinAcreditar::monto)
                .reduce(Dinero::mas);
        if (pendientes.isPresent()) {
            return Optional.of(new CobroRecibido(Estado.EN_REVISION, pendientes.get()));
        }
        return registradas.stream()
                .max(Comparator.comparing(
                                (RecargaSinAcreditar r) -> r.resueltaEn().orElse(r.recibidaEn()))
                        .thenComparing(RecargaSinAcreditar::id))
                .map(r -> new CobroRecibido(
                        ACREDITADA.equals(r.estado()) ? Estado.ACREDITADO : Estado.NO_COBRADO, r.monto()));
    }
}
