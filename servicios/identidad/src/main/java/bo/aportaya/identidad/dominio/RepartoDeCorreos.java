package bo.aportaya.identidad.dominio;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Condicion 158 · como se reparten los correos que identidad puede mandar en 24 horas corridas, que es la ventana con que la
 * casilla cuenta. Cada parte tiene su tope y cuanto puede gastar de ella una sola cuenta.
 *
 * <p>La reserva vale en los dos sentidos. {@link Parte#DINERO}, {@link Parte#RECUPERACION} e {@link Parte#INGRESO} tienen lugares
 * que nadie mas usa. {@link Parte#INTERNO} usa los suyos y ademas los que no usaron las que comparten con ella ({@link
 * #EN_COMUN}); como esas nunca pasan de su tope, lo del personal siempre queda.
 */
public record RepartoDeCorreos(Map<Parte, Tope> partes, int porNegocio, int avisoPorCiento) {

    /** Las que se prestan lugares: lo del personal, y lo que puede pedir alguien de afuera. */
    public static final Set<Parte> EN_COMUN = Set.of(Parte.ALTA, Parte.SOCIO, Parte.INTERNO);

    public enum Parte {
        /** El codigo que confirma el correo del alta: lo pide cualquiera, sin sesion. */
        ALTA,
        /** El codigo para elegir una clave nueva. */
        RECUPERACION,
        /** El segundo factor de una persona, cuando no confirma plata. */
        INGRESO,
        /** El codigo con que una cuenta aprobada confirma una operacion de dinero. */
        DINERO,
        /** La invitacion y el aviso a quien va a usar el portal de un negocio: los pide alguien de afuera. */
        SOCIO,
        /** El segundo factor del personal interno y sus invitaciones. */
        INTERNO
    }

    public enum Motivo {
        PERSONA,
        RED,
        NEGOCIO,
        PARTE,
        COMUN
    }

    /** {@code porRed}: cuantos se pueden pedir desde una misma red. Lo llevan las que se piden sin una cuenta aprobada. */
    public record Tope(int total, int porPersona, int porRed) {
        public Tope(int total, int porPersona) {
            this(total, porPersona, total);
        }
    }

    /** Lo ya mandado en la ventana, contado para el pedido que se esta resolviendo. */
    public record Uso(int enComun, int deLaParte, int deLaPersona, int deLaRed, int delNegocio) {}

    public RepartoDeCorreos {
        partes = new EnumMap<>(partes);
        for (Parte parte : Parte.values()) {
            Tope tope = partes.get(parte);
            if (tope == null || tope.total() < 1 || tope.porPersona() < 1 || tope.porRed() < 1) {
                throw new IllegalStateException(
                        "aportaya.correo.cupo: el tope de " + parte + " tiene que ser mayor que cero");
            }
        }
        if (porNegocio < 1 || avisoPorCiento < 1 || avisoPorCiento > 100) {
            throw new IllegalStateException(
                    "aportaya.correo.cupo: socio.por-negocio mayor que cero, y" + " aviso-por-ciento entre 1 y 100");
        }
    }

    public int total() {
        return partes.values().stream().mapToInt(Tope::total).sum();
    }

    /** Lo que suman las que se prestan lugares. */
    public int enComun() {
        return EN_COMUN.stream().mapToInt(this::de).sum();
    }

    public int de(Parte parte) {
        return partes.get(parte).total();
    }

    /** Vacio si entra uno mas. */
    public Optional<Motivo> rechazo(Parte parte, Uso uso) {
        if (uso.deLaPersona() >= partes.get(parte).porPersona()) {
            return Optional.of(Motivo.PERSONA);
        }
        if (uso.deLaRed() >= partes.get(parte).porRed()) {
            return Optional.of(Motivo.RED);
        }
        if (parte == Parte.SOCIO && uso.delNegocio() >= porNegocio) {
            return Optional.of(Motivo.NEGOCIO);
        }
        if (parte != Parte.INTERNO && uso.deLaParte() >= de(parte)) {
            return Optional.of(Motivo.PARTE);
        }
        return EN_COMUN.contains(parte) && uso.enComun() >= enComun() ? Optional.of(Motivo.COMUN) : Optional.empty();
    }

    /** Si con {@code usados} se acaba de llegar al porcentaje de aviso: una sola vez por subida, no en cada correo. */
    public boolean cruzaElAviso(int usados, int tope) {
        return usados == Math.ceilDiv((long) tope * avisoPorCiento, 100L);
    }
}
