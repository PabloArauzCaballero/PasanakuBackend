package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaTicket;
import bo.aportaya.conversaciones.dominio.soporte.ErroresDeSoporte;
import bo.aportaya.conversaciones.infraestructura.soporte.EncuestaRepositorio;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** CU-160 · la encuesta corta al cerrar: una por ticket. El candado del ticket hace que dos a la vez dejen una sola. */
@Service
public class CU160CalificarAtencion {

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;
    private final EncuestaRepositorio encuestas;
    private final ArmadoDeTickets vistas;

    public CU160CalificarAtencion(
            TransaccionDelChat tx, TicketRepositorio tickets, EncuestaRepositorio encuestas, ArmadoDeTickets vistas) {
        this.tx = tx;
        this.tickets = tickets;
        this.encuestas = encuestas;
        this.vistas = vistas;
    }

    public VistaTicket calificar(UUID ticketId, int puntaje, String comentario, ContextoSesion ctx) {
        String texto = comentario == null || comentario.isBlank() ? null : comentario.strip();
        return tx.ejecutar(ctx, dsl -> {
            var t = tickets.propio(dsl, ticketId, ctx.usuarioId(), true).orElseThrow(ErroresDeSoporte::noEncontrado);
            var previa = encuestas.deLosTickets(dsl, List.of(ticketId)).get(ticketId);
            if (previa != null) {
                if (previa.getPuntaje() != puntaje || !Objects.equals(previa.getComentario(), texto)) {
                    throw ErroresDeSoporte.yaCalificado();
                }
            } else if (!ArmadoDeTickets.calificable(t)) {
                throw ErroresDeSoporte.noCalificable();
            } else {
                encuestas.agregar(dsl, ticketId, puntaje, texto, tx.ahora());
            }
            return vistas.paraLaPersona(dsl, t, previa != null);
        });
    }
}
