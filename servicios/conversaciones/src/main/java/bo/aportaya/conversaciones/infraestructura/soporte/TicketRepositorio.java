package bo.aportaya.conversaciones.infraestructura.soporte;

import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_TICKET;
import static bo.aportaya.conversaciones.generado.Tables.TICKET_ATENCION;

import bo.aportaya.conversaciones.dominio.soporte.FiltroDeBandeja;
import bo.aportaya.conversaciones.generado.tables.records.TicketAtencionRecord;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** El ticket. Todo cambio se hace con la fila bloqueada ({@link #bloquear}) y la base sostiene R-TKT-02 y R-TKT-04. */
@Repository
public class TicketRepositorio {

    /** Los que no tienen plazo corriendo van al final de la bandeja. */
    static final OffsetDateTime SIN_PLAZO = OffsetDateTime.of(9999, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);

    private static final Field<OffsetDateTime> ORDEN =
            DSL.coalesce(TICKET_ATENCION.PROXIMO_VENCIMIENTO_EN, DSL.val(SIN_PLAZO));

    public static OffsetDateTime ordenDe(TicketAtencionRecord t) {
        return t.getProximoVencimientoEn() == null ? SIN_PLAZO : t.getProximoVencimientoEn();
    }

    /** Serializa las aperturas de una persona: el tope y el idCliente se cuentan viendo lo que otra acaba de escribir. */
    public void serializarAperturas(DSLContext dsl, UUID persona) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "soporte-aperturas:" + persona);
    }

    public TicketAtencionRecord nuevo(DSLContext dsl) {
        return dsl.newRecord(TICKET_ATENCION);
    }

    public Optional<TicketAtencionRecord> porIdCliente(DSLContext dsl, UUID persona, UUID idCliente) {
        return dsl.selectFrom(TICKET_ATENCION)
                .where(TICKET_ATENCION.PERSONA_ID.eq(persona).and(TICKET_ATENCION.ID_CLIENTE.eq(idCliente)))
                .fetchOptional();
    }

    public int sinCerrar(DSLContext dsl, UUID persona) {
        return dsl.fetchCount(
                TICKET_ATENCION, TICKET_ATENCION.PERSONA_ID.eq(persona).and(TICKET_ATENCION.ESTADO.ne("CERRADO")));
    }

    /** Cuando se abrieron los de la persona desde un momento, del mas viejo al mas nuevo. */
    public List<OffsetDateTime> abiertosDesde(DSLContext dsl, UUID persona, OffsetDateTime desde) {
        return dsl.select(TICKET_ATENCION.ABIERTO_EN)
                .from(TICKET_ATENCION)
                .where(TICKET_ATENCION.PERSONA_ID.eq(persona).and(TICKET_ATENCION.ABIERTO_EN.gt(desde)))
                .orderBy(TICKET_ATENCION.ABIERTO_EN)
                .fetch(TICKET_ATENCION.ABIERTO_EN);
    }

    public boolean existeCodigo(DSLContext dsl, String codigo) {
        return dsl.fetchExists(TICKET_ATENCION, TICKET_ATENCION.CODIGO.eq(codigo));
    }

    /** El de la persona, o vacio: la condicion de dueno va en la consulta, no en un {@code if} despues. */
    public Optional<TicketAtencionRecord> propio(DSLContext dsl, UUID id, UUID persona, boolean bloquear) {
        return uno(dsl, TICKET_ATENCION.ID.eq(id).and(TICKET_ATENCION.PERSONA_ID.eq(persona)), bloquear);
    }

    /** El que puede atender un operador: cualquiera menos el suyo (R-TKT-04). */
    public Optional<TicketAtencionRecord> ajeno(DSLContext dsl, UUID id, UUID operador, boolean bloquear) {
        return uno(dsl, TICKET_ATENCION.ID.eq(id).and(TICKET_ATENCION.PERSONA_ID.ne(operador)), bloquear);
    }

    /** Para lo que hace el sistema: el ticket, sea de quien sea. */
    public Optional<TicketAtencionRecord> bloquear(DSLContext dsl, UUID id) {
        return uno(dsl, TICKET_ATENCION.ID.eq(id), true);
    }

    /** Vencidos cuyo vencimiento todavia no se aviso. SKIP LOCKED: el que alguien atiende ahora queda para la proxima. */
    public List<TicketAtencionRecord> vencidosSinAvisar(DSLContext dsl, OffsetDateTime ahora, int lote) {
        return dsl.selectFrom(TICKET_ATENCION)
                .where(TICKET_ATENCION.PROXIMO_VENCIMIENTO_EN.le(ahora))
                .and(TICKET_ATENCION.VENCIMIENTO_AVISADO.isDistinctFrom(TICKET_ATENCION.PROXIMO_VENCIMIENTO_EN))
                .orderBy(TICKET_ATENCION.PROXIMO_VENCIMIENTO_EN, TICKET_ATENCION.ID)
                .limit(lote)
                .forUpdate()
                .skipLocked()
                .fetch();
    }

    /** Para el trabajo de cierre: solo si sigue RESUELTO desde antes del limite. */
    public Optional<TicketAtencionRecord> resueltoAntesDe(DSLContext dsl, UUID id, OffsetDateTime limite) {
        return uno(
                dsl,
                TICKET_ATENCION
                        .ID
                        .eq(id)
                        .and(TICKET_ATENCION.ESTADO.eq("RESUELTO"))
                        .and(TICKET_ATENCION.RESUELTO_EN.lt(limite)),
                true);
    }

    public List<UUID> resueltosAntesDe(DSLContext dsl, OffsetDateTime limite, int lote) {
        return dsl.select(TICKET_ATENCION.ID)
                .from(TICKET_ATENCION)
                .where(TICKET_ATENCION.ESTADO.eq("RESUELTO").and(TICKET_ATENCION.RESUELTO_EN.lt(limite)))
                .orderBy(TICKET_ATENCION.RESUELTO_EN, TICKET_ATENCION.ID)
                .limit(lote)
                .fetch(TICKET_ATENCION.ID);
    }

    /** Los de la persona, el movido mas recientemente primero. */
    public List<TicketAtencionRecord> deLaPersona(
            DSLContext dsl, UUID persona, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        Condition c = TICKET_ATENCION.PERSONA_ID.eq(persona);
        if (antesDe != null) {
            c = c.and(DSL.row(TICKET_ATENCION.ULTIMO_MOVIMIENTO_EN, TICKET_ATENCION.ID)
                    .lt(antesDe, antesDeId));
        }
        return dsl.selectFrom(TICKET_ATENCION)
                .where(c)
                .orderBy(TICKET_ATENCION.ULTIMO_MOVIMIENTO_EN.desc(), TICKET_ATENCION.ID.desc())
                .limit(limite)
                .fetch();
    }

    public List<TicketAtencionRecord> bandeja(
            DSLContext dsl,
            UUID operador,
            FiltroDeBandeja f,
            OffsetDateTime ahora,
            OffsetDateTime desde,
            UUID desdeId,
            int limite) {
        Condition c = TICKET_ATENCION.PERSONA_ID.ne(operador);
        c = f.estados().isEmpty()
                ? c.and(TICKET_ATENCION.ESTADO.ne("CERRADO"))
                : c.and(TICKET_ATENCION.ESTADO.in(f.estados()));
        if (f.prioridad() != null) {
            c = c.and(TICKET_ATENCION.PRIORIDAD.eq(f.prioridad()));
        }
        if (f.categoria() != null) {
            c = c.and(TICKET_ATENCION.CATEGORIA.eq(f.categoria()));
        }
        if ("MIOS".equals(f.asignacion())) {
            c = c.and(TICKET_ATENCION.ASIGNADO_A.eq(operador));
        } else if ("SIN_ASIGNAR".equals(f.asignacion())) {
            c = c.and(TICKET_ATENCION.ASIGNADO_A.isNull());
        }
        if (f.soloVencidos()) {
            c = c.and(TICKET_ATENCION.PROXIMO_VENCIMIENTO_EN.lt(ahora));
        }
        if (desde != null) {
            c = c.and(DSL.row(ORDEN, TICKET_ATENCION.ID).gt(desde, desdeId));
        }
        return dsl.selectFrom(TICKET_ATENCION)
                .where(c)
                .orderBy(ORDEN.asc(), TICKET_ATENCION.ID.asc())
                .limit(limite)
                .fetch();
    }

    /** Cuantos mensajes del otro lado hay despues de la lectura de este lado, por ticket. */
    public Map<UUID, Integer> noLeidos(DSLContext dsl, Collection<UUID> tickets, String ladoQueLee) {
        boolean persona = "PERSONA".equals(ladoQueLee);
        return dsl.select(TICKET_ATENCION.ID, DSL.count())
                .from(TICKET_ATENCION)
                .join(MENSAJE_TICKET)
                .on(MENSAJE_TICKET.TICKET_ATENCION_ID.eq(TICKET_ATENCION.ID))
                .and(MENSAJE_TICKET.SECUENCIA.gt(
                        persona ? TICKET_ATENCION.LEIDO_PERSONA : TICKET_ATENCION.LEIDO_SOPORTE))
                .and(MENSAJE_TICKET.LADO.ne(ladoQueLee))
                .where(TICKET_ATENCION.ID.in(tickets))
                .groupBy(TICKET_ATENCION.ID)
                .fetchMap(TICKET_ATENCION.ID, DSL.count());
    }

    /** La lectura avanza con GREATEST en la escritura y nunca pasa la ultima secuencia. */
    public void leer(DSLContext dsl, UUID ticket, String lado, long hasta) {
        var campo = "PERSONA".equals(lado) ? TICKET_ATENCION.LEIDO_PERSONA : TICKET_ATENCION.LEIDO_SOPORTE;
        dsl.update(TICKET_ATENCION)
                .set(campo, DSL.greatest(campo, DSL.least(DSL.val(hasta), TICKET_ATENCION.ULTIMA_SECUENCIA)))
                .where(TICKET_ATENCION.ID.eq(ticket))
                .execute();
    }

    /** La persona paso por su caso: con la cuenta suspendida o ya no. */
    public void anotarCuenta(DSLContext dsl, UUID ticket, boolean suspendida) {
        dsl.update(TICKET_ATENCION)
                .set(TICKET_ATENCION.CUENTA_SUSPENDIDA, suspendida)
                .where(TICKET_ATENCION.ID.eq(ticket).and(TICKET_ATENCION.CUENTA_SUSPENDIDA.ne(suspendida)))
                .execute();
    }

    private static Optional<TicketAtencionRecord> uno(DSLContext dsl, Condition c, boolean bloquear) {
        var consulta = dsl.selectFrom(TICKET_ATENCION).where(c);
        return bloquear ? consulta.forUpdate().fetchOptional() : consulta.fetchOptional();
    }
}
