package bo.aportaya.grupos.dominio;

import java.util.Optional;

/**
 * Si se puede invitar a alguien, y por que no.
 *
 * <p>Atomo puro. La regla que importa esta en el ultimo caso: **insistir tres veces
 * es recordar, insistir diez es acoso.** El tope de reenvios no es una cortesia con
 * el destinatario; es lo que impide que la plataforma se convierta en el canal por el
 * que alguien hostiga a otro.
 *
 * <p>Que el numero haya pedido no recibir, o que ya integre el grupo, no es un impedimento que se le
 * diga a quien invita: es un dato de la otra persona.
 */
public final class InvitacionAdmisible {

    /** Del catalogo cuando exista; por ahora, configuracion — nunca una constante suelta. */
    public static final int REENVIOS_POR_OMISION = 3;

    private InvitacionAdmisible() {}

    public static Optional<Motivo> impedimento(
            boolean hayCuposLibres, int enviosRealizados, int topeDeReenvios, boolean emisorHabilitado) {

        if (!emisorHabilitado) {
            return Optional.of(Motivo.EMISOR_NO_HABILITADO);
        }
        if (!hayCuposLibres) {
            return Optional.of(Motivo.SIN_CUPOS_LIBRES);
        }
        if (enviosRealizados >= topeDeReenvios) {
            return Optional.of(Motivo.TOPE_REENVIOS);
        }
        return Optional.empty();
    }

    public enum Motivo {
        SIN_CUPOS_LIBRES(1, "Este grupo ya no tiene cupos libres."),
        TOPE_REENVIOS(4, "Ya reenviaste esta invitacion demasiadas veces."),
        EMISOR_NO_HABILITADO(7, "No podes invitar a este grupo.");

        private final int numero;
        private final String mensaje;

        Motivo(int numero, String mensaje) {
            this.numero = numero;
            this.mensaje = mensaje;
        }

        public int numero() {
            return numero;
        }

        public String mensaje() {
            return mensaje;
        }
    }
}
