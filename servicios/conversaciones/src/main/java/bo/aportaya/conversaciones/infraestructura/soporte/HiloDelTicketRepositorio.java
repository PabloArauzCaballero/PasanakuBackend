package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.ADJUNTO_TICKET;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_TICKET;

import bo.aportaya.conversaciones.generado.tables.records.AdjuntoTicketRecord;
import bo.aportaya.conversaciones.generado.tables.records.MensajeTicketRecord;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/** Lo que se dijeron la persona y soporte, con sus fotos. Las notas internas NO pasan por aca (ADR-075 §4). */
@Repository
public class HiloDelTicketRepositorio {

    /** Serializa lo que escribe una persona: el tope por minuto y el idCliente ven lo que otro envio acaba de guardar. */
    public void serializar(DSLContext dsl, UUID autor) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "soporte-envios:" + autor);
    }

    public Optional<MensajeTicketRecord> porIdCliente(DSLContext dsl, UUID autor, UUID idCliente) {
        return dsl.selectFrom(MENSAJE_TICKET)
                .where(MENSAJE_TICKET.AUTOR_ID.eq(autor).and(MENSAJE_TICKET.ID_CLIENTE.eq(idCliente)))
                .fetchOptional();
    }

    public MensajeTicketRecord agregar(
            DSLContext dsl,
            UUID ticket,
            long secuencia,
            UUID autor,
            String lado,
            UUID idCliente,
            String texto,
            OffsetDateTime ahora) {
        MensajeTicketRecord m = dsl.newRecord(MENSAJE_TICKET);
        m.setId(UUID.randomUUID());
        m.setTicketAtencionId(ticket);
        m.setSecuencia(secuencia);
        m.setAutorId(autor);
        m.setLado(lado);
        m.setIdCliente(idCliente);
        m.setTexto(texto);
        m.setEnviadoEn(ahora);
        m.insert();
        return m;
    }

    /** Ascendente. Sin limites, los ultimos; {@code antes} hacia atras, {@code despues} hacia adelante. */
    public List<MensajeTicketRecord> pagina(DSLContext dsl, UUID ticket, Long antes, Long despues, int limite) {
        Condition c = MENSAJE_TICKET.TICKET_ATENCION_ID.eq(ticket);
        if (despues != null) {
            return dsl.selectFrom(MENSAJE_TICKET)
                    .where(c.and(MENSAJE_TICKET.SECUENCIA.gt(despues)))
                    .orderBy(MENSAJE_TICKET.SECUENCIA.asc())
                    .limit(limite)
                    .fetch();
        }
        if (antes != null) {
            c = c.and(MENSAJE_TICKET.SECUENCIA.lt(antes));
        }
        return dsl.selectFrom(MENSAJE_TICKET)
                .where(c)
                .orderBy(MENSAJE_TICKET.SECUENCIA.desc())
                .limit(limite)
                .fetch()
                .reversed();
    }

    /** De que lado es el ultimo mensaje. */
    public Optional<String> ultimoLado(DSLContext dsl, UUID ticket) {
        return dsl.select(MENSAJE_TICKET.LADO)
                .from(MENSAJE_TICKET)
                .where(MENSAJE_TICKET.TICKET_ATENCION_ID.eq(ticket))
                .orderBy(MENSAJE_TICKET.SECUENCIA.desc())
                .limit(1)
                .fetchOptional(MENSAJE_TICKET.LADO);
    }

    public List<OffsetDateTime> enviadosDesde(DSLContext dsl, UUID autor, OffsetDateTime desde) {
        return dsl.select(MENSAJE_TICKET.ENVIADO_EN)
                .from(MENSAJE_TICKET)
                .where(MENSAJE_TICKET.AUTOR_ID.eq(autor).and(MENSAJE_TICKET.ENVIADO_EN.gt(desde)))
                .orderBy(MENSAJE_TICKET.ENVIADO_EN)
                .fetch(MENSAJE_TICKET.ENVIADO_EN);
    }

    // ---------------------------------------------------------------- adjuntos

    public AdjuntoTicketRecord guardarAdjunto(
            DSLContext dsl,
            UUID ticket,
            UUID autor,
            String clave,
            String tipo,
            long bytes,
            String hash,
            OffsetDateTime ahora) {
        AdjuntoTicketRecord a = dsl.newRecord(ADJUNTO_TICKET);
        a.setId(UUID.randomUUID());
        a.setTicketAtencionId(ticket);
        a.setSubidoPor(autor);
        a.setClaveObjeto(clave);
        a.setTipoDetectado(tipo);
        a.setBytes(bytes);
        a.setHashArchivo(hash);
        a.setEstado("PENDIENTE");
        a.setCreadoEn(ahora);
        a.insert();
        return a;
    }

    /** Ata un adjunto PENDIENTE de ese ticket y de ese autor; {@code false} si no estaba disponible (R-TKT-03). */
    public boolean atar(DSLContext dsl, UUID adjunto, UUID ticket, UUID autor, UUID mensaje) {
        return dsl.update(ADJUNTO_TICKET)
                        .set(ADJUNTO_TICKET.MENSAJE_TICKET_ID, mensaje)
                        .set(ADJUNTO_TICKET.ESTADO, "ADJUNTO")
                        .where(ADJUNTO_TICKET.ID.eq(adjunto))
                        .and(ADJUNTO_TICKET.TICKET_ATENCION_ID.eq(ticket))
                        .and(ADJUNTO_TICKET.SUBIDO_POR.eq(autor))
                        .and(ADJUNTO_TICKET.ESTADO.eq("PENDIENTE"))
                        .execute()
                == 1;
    }

    /** Uno ya enviado, o el propio que todavia no se envio. */
    public Optional<AdjuntoTicketRecord> visible(DSLContext dsl, UUID ticket, UUID adjunto, UUID quien) {
        return dsl.selectFrom(ADJUNTO_TICKET)
                .where(ADJUNTO_TICKET.ID.eq(adjunto))
                .and(ADJUNTO_TICKET.TICKET_ATENCION_ID.eq(ticket))
                .and(ADJUNTO_TICKET
                        .ESTADO
                        .eq("ADJUNTO")
                        .or(ADJUNTO_TICKET.ESTADO.eq("PENDIENTE").and(ADJUNTO_TICKET.SUBIDO_POR.eq(quien))))
                .fetchOptional();
    }

    public Map<UUID, AdjuntoTicketRecord> adjuntosDe(DSLContext dsl, Collection<UUID> mensajes) {
        return dsl.selectFrom(ADJUNTO_TICKET)
                .where(ADJUNTO_TICKET.MENSAJE_TICKET_ID.in(mensajes))
                .fetchMap(ADJUNTO_TICKET.MENSAJE_TICKET_ID);
    }

    public List<OffsetDateTime> subidosDesde(DSLContext dsl, UUID autor, OffsetDateTime desde) {
        return dsl.select(ADJUNTO_TICKET.CREADO_EN)
                .from(ADJUNTO_TICKET)
                .where(ADJUNTO_TICKET.SUBIDO_POR.eq(autor).and(ADJUNTO_TICKET.CREADO_EN.gt(desde)))
                .orderBy(ADJUNTO_TICKET.CREADO_EN)
                .fetch(ADJUNTO_TICKET.CREADO_EN);
    }

    /** Subidos y nunca enviados. */
    public List<AdjuntoTicketRecord> abandonados(DSLContext dsl, OffsetDateTime antesDe, int lote) {
        return dsl.selectFrom(ADJUNTO_TICKET)
                .where(ADJUNTO_TICKET.ESTADO.eq("PENDIENTE").and(ADJUNTO_TICKET.CREADO_EN.lt(antesDe)))
                .orderBy(ADJUNTO_TICKET.CREADO_EN, ADJUNTO_TICKET.ID)
                .limit(lote)
                .fetch();
    }

    public boolean darDeBaja(DSLContext dsl, UUID adjunto) {
        return dsl.update(ADJUNTO_TICKET)
                        .set(ADJUNTO_TICKET.ESTADO, "DE_BAJA")
                        .where(ADJUNTO_TICKET.ID.eq(adjunto).and(ADJUNTO_TICKET.ESTADO.eq("PENDIENTE")))
                        .execute()
                == 1;
    }
}
