package bo.aportaya.identidad.dominio.puertos;

import bo.aportaya.identidad.dominio.OperacionAConfirmar;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Emitir y validar el segundo factor.
 *
 * <p>Puerto porque toca azar y reloj, y porque el codigo viaja por un canal. El
 * adaptador local de desarrollo no manda nada a ningun lado: deja el codigo en la
 * bandeja interna, que es el canal por omision ([[ADR-035]]).
 */
public interface DesafioDeFactor {

    /** Emite el desafio del INGRESO para el factor dado y devuelve el token que lo identifica. */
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
     * El desafio del INGRESO, diciendo si hay un codigo que sirve y, si no salio porque falta esperar, desde cuando pedirlo. Solo
     * para quien ya demostro su clave: el que no, no se entera de nada (CU-04 §2a).
     */
    default Emision emitirParaIngresar(UUID usuarioId, String tipoDeFactor, String destino) {
        return emitirParaIngresar(usuarioId, tipoDeFactor, destino, null);
    }

    /** Lo mismo, sabiendo desde donde se pide: {@code ip} cuenta para el tope de correos de una red, y puede faltar. */
    default Emision emitirParaIngresar(UUID usuarioId, String tipoDeFactor, String destino, String ip) {
        UUID id = emitir(usuarioId, tipoDeFactor, destino, ip);
        return entregaPorCorreoConfirmada(usuarioId) ? Emision.salio(id) : Emision.noSalio(Instant.EPOCH);
    }

    /**
     * El codigo por correo para algo que la persona pidio con su sesion abierta: a ella se le puede decir si no salio y desde
     * cuando volver a pedirlo. El correo nombra el acto (el proposito de {@code operacion}). {@code deDinero}: confirma una operacion, y gasta de la parte
     * de correos que es solo para eso. El codigo sirve solo para esa {@code operacion}: si ya hay uno vivo para ella se usa ese;
     * si el vivo es de otra, sale uno nuevo que lo reemplaza, o no sale ninguno y se dice desde cuando.
     */
    Emision emitirPorCorreo(UUID usuarioId, String destino, OperacionAConfirmar operacion, boolean deDinero);

    /** Con {@code id}, hay un codigo que sirve. Sin {@code id}, no hay ninguno: {@code desde} dice cuando volver a pedirlo. */
    record Emision(UUID id, Instant desde) {

        public static Emision salio(UUID id) {
            return new Emision(id, null);
        }

        /** Presente si no hay codigo porque falta esperar; vacio si lo hay, o si el correo fallo y se puede reintentar ya. */
        public Optional<Instant> espera(Instant ahora) {
            return Optional.ofNullable(desde).filter(ahora::isBefore);
        }

        public static Emision noSalio(Instant desde) {
            return new Emision(null, desde);
        }
    }

    /**
     * {@code true} si el ultimo desafio de INGRESO de este usuario salio por correo y el proveedor
     * acepto el mensaje. Asi el ingreso puede decirle a la app que el codigo ya viaja,
     * en lugar de pedirlo sin confirmar el envio. Por omision, {@code false}.
     */
    default boolean entregaPorCorreoConfirmada(UUID usuarioId) {
        return false;
    }

    /** {@code true} si el valor presentado corresponde al desafio de INGRESO vigente. */
    boolean validar(UUID usuarioId, String tipoDeFactor, String valorPresentado);

    /** {@code true} si el valor presentado corresponde al desafio vigente de ESA operacion, y de ninguna otra. */
    boolean validarPara(OperacionAConfirmar operacion, UUID usuarioId, String tipoDeFactor, String valorPresentado);
}
