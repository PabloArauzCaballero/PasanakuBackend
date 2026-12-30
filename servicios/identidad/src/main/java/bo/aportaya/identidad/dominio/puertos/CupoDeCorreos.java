package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.RepartoDeCorreos.Motivo;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Condicion 158 · el lugar que ocupa cada correo que identidad manda por la casilla compartida. Se pide ANTES de mandar; sin
 * lugar no se manda. Lo comparten todas las replicas.
 */
public interface CupoDeCorreos {

    /** El codigo del segundo factor. El del personal interno sale de la parte reservada. Si falta {@code ip} (ya tiene la sesion
     * abierta), cuenta la red desde la que entro. */
    Lugar paraIngresar(UUID usuarioId, String ip);

    /** El codigo con que una persona confirma una operacion de dinero. Su parte es la mas grande y no la usa nada mas. */
    Lugar paraConfirmarDinero(UUID usuarioId);

    /** Una invitacion del personal. */
    Lugar paraInvitar(UUID usuarioId);

    /**
     * La invitacion o el aviso a quien va a usar el portal de un negocio. Va contra el negocio que lo pide; si {@code negocioId}
     * es nulo, contra el ultimo que le escribio a esa persona. Los que no se sabe de quien son comparten un solo tope.
     */
    Lugar paraInvitarDeSocio(UUID usuarioId, UUID negocioId);

    /** El correo no salio: el lugar vuelve, salvo que no se sepa si el proveedor llego a mandarlo. */
    void devolver(UUID reserva, RuntimeException fallo);

    /** {@code reserva} si hay lugar; si no, por que no y desde cuando se libera uno. */
    record Lugar(UUID reserva, Motivo motivo, OffsetDateTime desde) {

        public static Lugar reservado(UUID reserva) {
            return new Lugar(reserva, null, null);
        }

        public static Lugar lleno(Motivo motivo, OffsetDateTime desde) {
            return new Lugar(null, motivo, desde);
        }

        public boolean hay() {
            return reserva != null;
        }
    }
}
