package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.RECLAMO_ENTREGA;

import bo.aportaya.conversaciones.generado.tables.records.ReclamoEntregaRecord;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * El reclamo de entrega (CU-162). Su {@code id} es el {@code reclamoId} de publicidad. Se bloquea siempre DESPUES de su
 * ticket, y la base sostiene R-TKT-05.
 */
@Repository
public class ReclamoDeEntregaRepositorio {

    private final Outbox outbox = new Outbox("conversaciones");

    public ReclamoEntregaRecord nuevo(DSLContext dsl) {
        return dsl.newRecord(RECLAMO_ENTREGA);
    }

    public Optional<ReclamoEntregaRecord> ver(DSLContext dsl, UUID reclamo) {
        return dsl.selectFrom(RECLAMO_ENTREGA)
                .where(RECLAMO_ENTREGA.ID.eq(reclamo))
                .fetchOptional();
    }

    public Optional<ReclamoEntregaRecord> bloquearDelTicket(DSLContext dsl, UUID ticket) {
        return dsl.selectFrom(RECLAMO_ENTREGA)
                .where(RECLAMO_ENTREGA.TICKET_ATENCION_ID.eq(ticket))
                .forUpdate()
                .fetchOptional();
    }

    public Map<UUID, ReclamoEntregaRecord> deLosTickets(DSLContext dsl, Collection<UUID> tickets) {
        return tickets.isEmpty()
                ? Map.of()
                : dsl.selectFrom(RECLAMO_ENTREGA)
                        .where(RECLAMO_ENTREGA.TICKET_ATENCION_ID.in(tickets))
                        .fetchMap(RECLAMO_ENTREGA.TICKET_ATENCION_ID);
    }

    private static final List<String> ABIERTOS = List.of("ESPERANDO_CLIENTE", "EN_REVISION");

    /** Solo si sigue abierto y no hay otra propuesta esperando. */
    public boolean proponer(
            DSLContext dsl, UUID reclamo, String resolucion, String motivo, UUID quien, OffsetDateTime ahora) {
        return dsl.update(RECLAMO_ENTREGA)
                        .set(RECLAMO_ENTREGA.PROPUESTA_RESOLUCION, resolucion)
                        .set(RECLAMO_ENTREGA.PROPUESTA_MOTIVO, motivo)
                        .set(RECLAMO_ENTREGA.PROPUESTA_POR, quien)
                        .set(RECLAMO_ENTREGA.PROPUESTA_EN, ahora)
                        .where(RECLAMO_ENTREGA.ID.eq(reclamo))
                        .and(RECLAMO_ENTREGA.ESTADO.in(ABIERTOS))
                        .and(RECLAMO_ENTREGA.PROPUESTA_POR.isNull())
                        .execute()
                == 1;
    }

    /** La precondicion va en la escritura: abierto, con ESA propuesta y confirmado por otra persona. */
    public boolean confirmar(DSLContext dsl, UUID reclamo, String resolucion, UUID quien, OffsetDateTime ahora) {
        return dsl.update(RECLAMO_ENTREGA)
                        .set(RECLAMO_ENTREGA.ESTADO, "RESUELTO")
                        .set(RECLAMO_ENTREGA.RESOLUCION, RECLAMO_ENTREGA.PROPUESTA_RESOLUCION)
                        .set(RECLAMO_ENTREGA.MOTIVO_RESOLUCION, RECLAMO_ENTREGA.PROPUESTA_MOTIVO)
                        .set(RECLAMO_ENTREGA.RESUELTO_POR, quien)
                        .set(RECLAMO_ENTREGA.RESUELTO_EN, ahora)
                        .where(RECLAMO_ENTREGA.ID.eq(reclamo))
                        .and(RECLAMO_ENTREGA.ESTADO.in(ABIERTOS))
                        .and(RECLAMO_ENTREGA.PROPUESTA_RESOLUCION.eq(resolucion))
                        .and(RECLAMO_ENTREGA.PROPUESTA_POR.ne(quien))
                        .execute()
                == 1;
    }

    public boolean retirarPropuesta(DSLContext dsl, UUID reclamo) {
        return dsl.update(RECLAMO_ENTREGA)
                        .setNull(RECLAMO_ENTREGA.PROPUESTA_RESOLUCION)
                        .setNull(RECLAMO_ENTREGA.PROPUESTA_MOTIVO)
                        .setNull(RECLAMO_ENTREGA.PROPUESTA_POR)
                        .setNull(RECLAMO_ENTREGA.PROPUESTA_EN)
                        .where(RECLAMO_ENTREGA.ID.eq(reclamo))
                        .and(RECLAMO_ENTREGA.ESTADO.in(ABIERTOS))
                        .and(RECLAMO_ENTREGA.PROPUESTA_POR.isNotNull())
                        .execute()
                == 1;
    }

    /**
     * {@code aportaya.conversaciones.reclamo_de_entrega_resuelto}: publicidad se lo pide al nucleo. El motivo no viaja.
     */
    public void publicarResolucion(DSLContext dsl, ReclamoEntregaRecord r, UUID correlacion) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "conversaciones.reclamo_de_entrega_resuelto",
                        "reclamo_entrega",
                        r.getId(),
                        Map.of(
                                "reclamoId", r.getId().toString(),
                                "compraId", r.getCompraId().toString(),
                                "resolucion", String.valueOf(r.getResolucion()),
                                "resueltoPor", r.getResueltoPor().toString(),
                                "version", String.valueOf(1),
                                "ocurridoEn", r.getResueltoEn().toString()),
                        correlacion));
    }
}
