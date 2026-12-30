package bo.aportaya.conversaciones.aplicacion.soporte;

import bo.aportaya.conversaciones.aplicacion.chat.TransaccionDelChat;
import bo.aportaya.conversaciones.infraestructura.soporte.TicketRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Si un caso de soporte es de esa persona (R-BIL-58). Lo pregunta {@code aportes}; ajeno e inexistente contestan lo mismo. */
@Service
public class TitularDelTicket {

    private final TransaccionDelChat tx;
    private final TicketRepositorio tickets;

    public TitularDelTicket(TransaccionDelChat tx, TicketRepositorio tickets) {
        this.tx = tx;
        this.tickets = tickets;
    }

    public boolean esDe(UUID ticketId, UUID persona, ContextoSesion quienPregunta) {
        return tx.ejecutar(quienPregunta, dsl -> tickets.propio(dsl, ticketId, persona, false)
                .isPresent());
    }
}
