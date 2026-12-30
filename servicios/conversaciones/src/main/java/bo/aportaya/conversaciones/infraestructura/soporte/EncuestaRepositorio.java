package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.ENCUESTA_TICKET;

import bo.aportaya.conversaciones.generado.tables.records.EncuestaTicketRecord;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Como califico la persona la atencion: una por ticket y sin UPDATE (R-TKT-06). */
@Repository
public class EncuestaRepositorio {

    public Map<UUID, EncuestaTicketRecord> deLosTickets(DSLContext dsl, Collection<UUID> tickets) {
        return dsl.selectFrom(ENCUESTA_TICKET)
                .where(ENCUESTA_TICKET.TICKET_ATENCION_ID.in(tickets))
                .fetchMap(ENCUESTA_TICKET.TICKET_ATENCION_ID);
    }

    public void agregar(DSLContext dsl, UUID ticket, int puntaje, String comentario, OffsetDateTime ahora) {
        dsl.insertInto(ENCUESTA_TICKET)
                .set(ENCUESTA_TICKET.ID, UUID.randomUUID())
                .set(ENCUESTA_TICKET.TICKET_ATENCION_ID, ticket)
                .set(ENCUESTA_TICKET.PUNTAJE, (short) puntaje)
                .set(ENCUESTA_TICKET.COMENTARIO, comentario)
                .set(ENCUESTA_TICKET.CREADA_EN, ahora)
                .execute();
    }
}
