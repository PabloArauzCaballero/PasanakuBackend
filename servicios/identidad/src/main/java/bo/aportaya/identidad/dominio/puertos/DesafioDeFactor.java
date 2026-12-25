package bo.aportaya.identidad.dominio.puertos;

import java.time.Instant;
import java.util.UUID;

/**
 * Emitir y validar el segundo factor.
 *
 * <p>Puerto porque toca azar y reloj, y porque el codigo viaja por un canal. El
 * adaptador local de desarrollo no manda nada a ningun lado: deja el codigo en la
 * bandeja interna, que es el canal por omision ([[ADR-035]]).
 */
public interface DesafioDeFactor {

    /** Emite el desafio para el factor dado y devuelve el token que lo identifica. */
    UUID emitir(UUID usuarioId, String tipoDeFactor);

    /**
     * Emite el desafio y, si el factor viaja por un canal ({@code CORREO}), lo entrega
     * en {@code destino}. Por omision es el {@link #emitir(UUID, String)} de siempre:
     * un factor que no viaja (TOTP, respaldo) no tiene a donde mandarse.
     */
    default UUID emitir(UUID usuarioId, String tipoDeFactor, String destino) {
        return emitir(usuarioId, tipoDeFactor);
    }

    /** Lo mismo, sabiendo desde donde se pide: {@code ip} cuenta para el tope de correos de una red, y puede faltar. */
    default UUID emitir(UUID usuarioId, String tipoDeFactor, String destino, String ip) {
        return emitir(usuarioId, tipoDeFactor, destino);
    }

    /**
     * El codigo por correo para algo que la persona pidio con su sesion abierta: a ella se le puede decir si no salio y desde
     * cuando volver a pedirlo. {@code deDinero}: confirma una operacion, y gasta de la parte de correos que es solo para eso.
     */
    default Emision emitirPorCorreo(UUID usuarioId, String destino, boolean deDinero) {
        return Emision.salio(emitir(usuarioId, "CORREO", destino));
    }

    /** Con {@code id}, hay un codigo que sirve. Sin {@code id}, no hay ninguno: {@code desde} dice cuando volver a pedirlo. */
    record Emision(UUID id, Instant desde) {

        public static Emision salio(UUID id) {
            return new Emision(id, null);
        }

        public static Emision noSalio(Instant desde) {
            return new Emision(null, desde);
        }
    }

    /**
     * {@code true} si el ultimo desafio de este usuario salio por correo y el proveedor
     * acepto el mensaje. Asi el ingreso puede decirle a la app que el codigo ya viaja,
     * en lugar de pedirlo sin confirmar el envio. Por omision, {@code false}.
     */
    default boolean entregaPorCorreoConfirmada(UUID usuarioId) {
        return false;
    }

    /** {@code true} si el valor presentado corresponde al desafio vigente. */
    boolean validar(UUID usuarioId, String tipoDeFactor, String valorPresentado);
}
