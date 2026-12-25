package bo.aportaya.identidad.dominio;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Condicion 158 · como se reparten los correos que identidad puede mandar en 24 horas corridas, que es la ventana con que la
 * casilla cuenta. Cada parte tiene su tope y cuanto puede gastar de ella una sola cuenta.
 *
 * <p>{@link Parte#INTERNO} es la reservada: usa lo suyo y ademas lo que las otras no usaron. Como las otras nunca pasan de su
 * tope, lo reservado siempre queda.
 */
public record RepartoDeCorreos(Map<Parte, Tope> partes, int porRed, int avisoPorCiento) {

    public enum Parte {
        /** El codigo que confirma el correo del alta: lo pide cualquiera, sin sesion. */
        ALTA,
        /** El codigo para elegir una clave nueva. */
        RECUPERACION,
        /** El segundo factor de una persona, cuando no confirma plata. */
        INGRESO,
        /** El codigo con que una cuenta aprobada confirma una operacion de dinero. */
        DINERO,
        /** El segundo factor del personal interno y las invitaciones. */
        INTERNO
    }

    public enum Motivo {
        PERSONA,
        RED,
        PARTE,
        TOTAL
    }

    public record Tope(int total, int porPersona) {}

    /** Lo ya mandado en la ventana, contado para el pedido que se esta resolviendo. */
    public record Uso(int total, int deLaParte, int deLaPersona, int deLaRed) {}

    public RepartoDeCorreos {
        partes = new EnumMap<>(partes);
        for (Parte parte : Parte.values()) {
            Tope tope = partes.get(parte);
            if (tope == null || tope.total() < 1 || tope.porPersona() < 1) {
                throw new IllegalStateException(
                        "aportaya.correo.cupo: el tope de " + parte + " tiene que ser mayor que cero");
            }
        }
        if (porRed < 1 || avisoPorCiento < 1 || avisoPorCiento > 100) {
            throw new IllegalStateException(
                    "aportaya.correo.cupo: alta-por-red mayor que cero y aviso-por-ciento entre 1 y 100");
        }
    }

    public int total() {
        return partes.values().stream().mapToInt(Tope::total).sum();
    }

    public int de(Parte parte) {
        return partes.get(parte).total();
    }

    /** Vacio si entra uno mas. */
    public Optional<Motivo> rechazo(Parte parte, Uso uso) {
        if (uso.deLaPersona() >= partes.get(parte).porPersona()) {
            return Optional.of(Motivo.PERSONA);
        }
        if (uso.deLaRed() >= porRed) {
            return Optional.of(Motivo.RED);
        }
        if (parte != Parte.INTERNO && uso.deLaParte() >= de(parte)) {
            return Optional.of(Motivo.PARTE);
        }
        return uso.total() >= total() ? Optional.of(Motivo.TOTAL) : Optional.empty();
    }

    /** Si con {@code usados} se acaba de llegar al porcentaje de aviso: una sola vez por subida, no en cada correo. */
    public boolean cruzaElAviso(int usados, int tope) {
        return usados == Math.ceilDiv((long) tope * avisoPorCiento, 100L);
    }
}
