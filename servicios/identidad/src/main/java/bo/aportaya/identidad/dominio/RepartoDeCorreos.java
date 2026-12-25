package bo.aportaya.identidad.dominio;

import java.util.Optional;

/**
 * Condicion 158 · como se reparten los correos que identidad puede mandar en 24 horas corridas, que es la ventana con que la
 * casilla cuenta. Cada parte tiene su tope; {@link Parte#INTERNO} es la reservada: usa lo suyo y ademas lo que las otras no
 * usaron. Como las otras nunca pasan de su tope, lo reservado siempre queda.
 */
public record RepartoDeCorreos(
        int alta, int recuperacion, int ingreso, int interno, int porPersona, int porRed, int avisoPorCiento) {

    public enum Parte {
        /** El codigo que confirma el correo del alta: lo pide cualquiera, sin sesion. */
        ALTA,
        /** El codigo para elegir una clave nueva. */
        RECUPERACION,
        /** El segundo factor de una persona. */
        INGRESO,
        /** El segundo factor del personal interno y las invitaciones. */
        INTERNO
    }

    public enum Motivo {
        PERSONA,
        RED,
        PARTE,
        TOTAL
    }

    /** Lo ya mandado en la ventana, contado para el pedido que se esta resolviendo. */
    public record Uso(int total, int deLaParte, int deLaPersona, int deLaRed) {}

    public RepartoDeCorreos {
        if (alta < 1 || recuperacion < 1 || ingreso < 1 || interno < 1 || porPersona < 1 || porRed < 1) {
            throw new IllegalStateException("aportaya.correo.cupo: todos los topes tienen que ser mayores que cero");
        }
        if (avisoPorCiento < 1 || avisoPorCiento > 100) {
            throw new IllegalStateException("aportaya.correo.cupo: aviso-por-ciento va entre 1 y 100");
        }
    }

    public int total() {
        return alta + recuperacion + ingreso + interno;
    }

    public int de(Parte parte) {
        return switch (parte) {
            case ALTA -> alta;
            case RECUPERACION -> recuperacion;
            case INGRESO -> ingreso;
            case INTERNO -> interno;
        };
    }

    /** Vacio si entra uno mas. */
    public Optional<Motivo> rechazo(Parte parte, Uso uso) {
        if (uso.deLaPersona() >= porPersona) {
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
        long umbral = Math.ceilDiv((long) tope * avisoPorCiento, 100L);
        return usados == umbral;
    }
}
