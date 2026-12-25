package bo.aportaya.nucleofinanciero.dominio;

import java.util.Optional;
import java.util.stream.Stream;

/**
 * Los hechos de otros servicios que mueven plata entre billeteras ademas de dejar su asiento. El orden es el de aplicacion: la
 * cobertura pone en el pozo lo que despues sale en la entrega.
 */
public enum HechoConBilletera {
    /** El fondo de garantia pone la cuota que no se pago: sale de la billetera del fondo y entra en la del grupo. */
    COBERTURA("garantia.cobertura_aplicada", "COBERTURA_GARANTIA", "COBERTURA_INCUMPLIMIENTO", "cobertura-aplicada:"),
    /** El pozo salio hacia el beneficiario: sale de la billetera del grupo. */
    ENTREGA("entregas.desembolso_acreditado", "ENTREGA_DE_FONDO", "ENTREGA_FONDO", "entrega-acreditada:");

    private final String evento;
    private final String tipoDeTransaccion;
    private final String origenDeTransaccion;
    private final String prefijoDeClave;

    HechoConBilletera(String evento, String tipoDeTransaccion, String origenDeTransaccion, String prefijoDeClave) {
        this.evento = evento;
        this.tipoDeTransaccion = tipoDeTransaccion;
        this.origenDeTransaccion = origenDeTransaccion;
        this.prefijoDeClave = prefijoDeClave;
    }

    public static Optional<HechoConBilletera> delEvento(String tipo) {
        return Stream.of(values()).filter(h -> h.evento.equals(tipo)).findFirst();
    }

    /** El {@code origen_tipo} de su asiento. */
    public String origenDelAsiento() {
        return name();
    }

    public String evento() {
        return evento;
    }

    public String tipoDeTransaccion() {
        return tipoDeTransaccion;
    }

    public String origenDeTransaccion() {
        return origenDeTransaccion;
    }

    public String prefijoDeClave() {
        return prefijoDeClave;
    }
}
