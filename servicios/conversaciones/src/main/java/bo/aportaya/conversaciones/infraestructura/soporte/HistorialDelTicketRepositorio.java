package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.EVENTO_TICKET;
import static bo.aportaya.conversaciones.generado.Tables.NOTA_TICKET;

import bo.aportaya.conversaciones.generado.tables.records.EventoTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.NotaTicketRecord;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * El historial (append-only) y las notas internas. SOLO lo usan los casos de uso de CU-161 y el avance del ticket:
 * ninguna ruta de participante llega a esta clase, y {@code CU161AtenderTest} lo comprueba.
 */
@Repository
public class HistorialDelTicketRepositorio {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final Outbox outbox = new Outbox("conversaciones");

    /** Una fila del historial. {@code datos}: estados, prioridades, ids y el motivo del operador; nunca el hilo. */
    public void registrar(
            DSLContext dsl,
            UUID ticket,
            long version,
            String tipo,
            UUID actor,
            Map<String, String> datos,
            OffsetDateTime ahora) {
        EventoTicketRecord e = dsl.newRecord(EVENTO_TICKET);
        e.setId(UUID.randomUUID());
        e.setTicketAtencionId(ticket);
        e.setVersion(version);
        e.setTipo(tipo);
        e.setActorId(actor);
        e.setDatos(JSONB.valueOf(escribir(datos)));
        e.setOcurridoEn(ahora);
        e.insert();
    }

    /** {@code aportaya.conversaciones.ticket_actualizado}: fan-out entre replicas. Solo identificadores. */
    public void publicar(
            DSLContext dsl,
            UUID ticket,
            UUID persona,
            long secuencia,
            long version,
            String tipo,
            boolean visibleParaPersona,
            OffsetDateTime ahora,
            UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.ticket_actualizado",
                        "ticket_atencion",
                        ticket,
                        Map.of(
                                "ticketId", ticket.toString(),
                                "personaId", persona.toString(),
                                "secuencia", String.valueOf(secuencia),
                                "version", String.valueOf(version),
                                "tipo", String.valueOf(tipo),
                                "visibleParaPersona", String.valueOf(visibleParaPersona),
                                "ocurridoEn", ahora.toString()),
                        correlacion));
    }

    /** {@code aportaya.conversaciones.ticket_respondido}: el push a la persona. Sin texto ni quien respondio. */
    public void publicarRespuesta(DSLContext dsl, UUID ticket, UUID persona, String codigo, long secuencia, UUID corr) {
        avisarALaPersona(dsl, ticket, persona, codigo, secuencia, "RESPUESTA", corr);
    }

    /** El mismo aviso, cuando lo nuevo no es un mensaje sino un reclamo que espera su respuesta. */
    public void publicarReclamo(DSLContext dsl, UUID ticket, UUID persona, String codigo, long secuencia, UUID corr) {
        avisarALaPersona(dsl, ticket, persona, codigo, secuencia, "RECLAMO_DE_ENTREGA", corr);
    }

    private void avisarALaPersona(
            DSLContext dsl, UUID ticket, UUID persona, String codigo, long secuencia, String novedad, UUID corr) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.ticket_respondido",
                        "ticket_atencion",
                        ticket,
                        Map.of(
                                "ticketId", ticket.toString(),
                                "personaId", persona.toString(),
                                "codigo", codigo,
                                "secuencia", String.valueOf(secuencia),
                                "novedad", novedad),
                        corr));
    }

    /** {@code aportaya.conversaciones.ticket_vencido}: el aviso al equipo. {@code operador} vacio: nadie lo tomo. */
    public void publicarVencido(
            DSLContext dsl, UUID ticket, String codigo, UUID operador, OffsetDateTime vencio, UUID corr) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.ticket_vencido",
                        "ticket_atencion",
                        ticket,
                        Map.of(
                                "ticketId",
                                ticket.toString(),
                                "codigo",
                                codigo,
                                "operadorId",
                                operador == null ? "" : operador.toString(),
                                "vencioEn",
                                vencio.toString()),
                        corr));
    }

    public List<EventoTicketRecord> historial(DSLContext dsl, UUID ticket, Long antesDeVersion, int limite) {
        var c = EVENTO_TICKET.TICKET_ATENCION_ID.eq(ticket);
        if (antesDeVersion != null) {
            c = c.and(EVENTO_TICKET.VERSION.lt(antesDeVersion));
        }
        return dsl.selectFrom(EVENTO_TICKET)
                .where(c)
                .orderBy(EVENTO_TICKET.VERSION.desc())
                .limit(limite)
                .fetch();
    }

    public static Map<String, String> datos(EventoTicketRecord e) {
        try {
            return JSON.readValue(e.getDatos().data(), new TypeReference<Map<String, String>>() {});
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("evento_ticket.datos no es JSON", ilegible);
        }
    }

    public Optional<NotaTicketRecord> notaPorIdCliente(DSLContext dsl, UUID autor, UUID idCliente) {
        return dsl.selectFrom(NOTA_TICKET)
                .where(NOTA_TICKET.AUTOR_ID.eq(autor).and(NOTA_TICKET.ID_CLIENTE.eq(idCliente)))
                .fetchOptional();
    }

    public NotaTicketRecord anotar(
            DSLContext dsl, UUID ticket, UUID autor, UUID idCliente, String texto, OffsetDateTime ahora) {
        NotaTicketRecord n = dsl.newRecord(NOTA_TICKET);
        n.setId(UUID.randomUUID());
        n.setTicketAtencionId(ticket);
        n.setAutorId(autor);
        n.setIdCliente(idCliente);
        n.setTexto(texto);
        n.setCreadaEn(ahora);
        n.insert();
        return n;
    }

    /** La mas nueva primero. */
    public List<NotaTicketRecord> notas(
            DSLContext dsl, UUID ticket, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        var c = NOTA_TICKET.TICKET_ATENCION_ID.eq(ticket);
        if (antesDe != null) {
            c = c.and(DSL.row(NOTA_TICKET.CREADA_EN, NOTA_TICKET.ID).lt(antesDe, antesDeId));
        }
        return dsl.selectFrom(NOTA_TICKET)
                .where(c)
                .orderBy(NOTA_TICKET.CREADA_EN.desc(), NOTA_TICKET.ID.desc())
                .limit(limite)
                .fetch();
    }

    private static String escribir(Map<String, String> datos) {
        try {
            return JSON.writeValueAsString(datos);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("datos del historial ilegibles", e);
        }
    }
}
