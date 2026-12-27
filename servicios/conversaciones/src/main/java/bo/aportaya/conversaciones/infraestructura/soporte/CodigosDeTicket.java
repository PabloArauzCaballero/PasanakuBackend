package bo.aportaya.conversaciones.infraestructura.soporte;

import java.security.SecureRandom;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** El codigo con el que se nombra un ticket. Sin 0/O, 1/I/L ni U: se dicta por telefono. */
@Component
public class CodigosDeTicket {

    private static final String ALFABETO = "23456789ABCDEFGHJKMNPQRSTVWXYZ";
    private static final int LARGO = 8;

    private final SecureRandom azar = new SecureRandom();
    private final TicketRepositorio tickets;

    public CodigosDeTicket(TicketRepositorio tickets) {
        this.tickets = tickets;
    }

    public String libre(DSLContext dsl) {
        String codigo;
        do {
            var s = new StringBuilder("SOP-");
            for (int i = 0; i < LARGO; i++) {
                s.append(ALFABETO.charAt(azar.nextInt(ALFABETO.length())));
            }
            codigo = s.toString();
        } while (tickets.existeCodigo(dsl, codigo));
        return codigo;
    }
}
