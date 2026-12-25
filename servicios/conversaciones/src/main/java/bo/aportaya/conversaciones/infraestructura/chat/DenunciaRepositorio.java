package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.DENUNCIA_MENSAJE;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_CHAT;

import bo.aportaya.conversaciones.dominio.chat.DenunciaDelChat;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Las denuncias de mensajes (CU-158): una por persona y mensaje (UNIQUE de la base, no un SELECT previo) y la
 * resolucion con la precondicion {@code estado = 'ABIERTA'} en el UPDATE.
 */
@Repository
public class DenunciaRepositorio {

    /** Vacio si esa persona ya denuncio ese mensaje (409 AP-CU158-02). */
    public Optional<UUID> crear(
            DSLContext dsl, UUID mensaje, UUID denunciadaPor, String motivo, String detalle, OffsetDateTime ahora) {
        return dsl.insertInto(DENUNCIA_MENSAJE)
                .set(DENUNCIA_MENSAJE.ID, UUID.randomUUID())
                .set(DENUNCIA_MENSAJE.MENSAJE_CHAT_ID, mensaje)
                .set(DENUNCIA_MENSAJE.DENUNCIADA_POR, denunciadaPor)
                .set(DENUNCIA_MENSAJE.MOTIVO, motivo)
                .set(DENUNCIA_MENSAJE.DETALLE, detalle)
                .set(DENUNCIA_MENSAJE.ESTADO, "ABIERTA")
                .set(DENUNCIA_MENSAJE.CREADA_EN, ahora)
                .onConflict(DENUNCIA_MENSAJE.MENSAJE_CHAT_ID, DENUNCIA_MENSAJE.DENUNCIADA_POR)
                .doNothing()
                .returning(DENUNCIA_MENSAJE.ID)
                .fetchOptional()
                .map(r -> r.getId());
    }

    public Optional<DenunciaDelChat> ver(DSLContext dsl, UUID id) {
        return base(dsl).where(DENUNCIA_MENSAJE.ID.eq(id)).fetchOptional().map(DenunciaRepositorio::aDominio);
    }

    /** Por (creada_en ASC, id ASC): la mas vieja primero, con cursor de busqueda. */
    public List<DenunciaDelChat> pagina(
            DSLContext dsl, String estado, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        Condition c = DENUNCIA_MENSAJE.ESTADO.eq(estado);
        if (despuesDe != null && despuesDeId != null) {
            c = c.and(DSL.row(DENUNCIA_MENSAJE.CREADA_EN, DENUNCIA_MENSAJE.ID).gt(despuesDe, despuesDeId));
        }
        return base(dsl)
                .where(c)
                .orderBy(DENUNCIA_MENSAJE.CREADA_EN.asc(), DENUNCIA_MENSAJE.ID.asc())
                .limit(limite)
                .fetch()
                .map(DenunciaRepositorio::aDominio);
    }

    public boolean resolver(DSLContext dsl, UUID id, String decision, UUID resueltaPor, OffsetDateTime ahora) {
        return dsl.update(DENUNCIA_MENSAJE)
                        .set(DENUNCIA_MENSAJE.ESTADO, decision)
                        .set(DENUNCIA_MENSAJE.RESUELTA_POR, resueltaPor)
                        .set(DENUNCIA_MENSAJE.RESUELTA_EN, ahora)
                        .where(DENUNCIA_MENSAJE.ID.eq(id).and(DENUNCIA_MENSAJE.ESTADO.eq("ABIERTA")))
                        .execute()
                == 1;
    }

    public boolean hayAbiertas(DSLContext dsl, UUID mensaje) {
        return dsl.fetchExists(
                DENUNCIA_MENSAJE,
                DENUNCIA_MENSAJE.MENSAJE_CHAT_ID.eq(mensaje).and(DENUNCIA_MENSAJE.ESTADO.eq("ABIERTA")));
    }

    private static org.jooq.SelectOnConditionStep<Record> base(DSLContext dsl) {
        return dsl.select(DENUNCIA_MENSAJE.fields())
                .select(MENSAJE_CHAT.CONVERSACION_ID)
                .from(DENUNCIA_MENSAJE)
                .join(MENSAJE_CHAT)
                .on(MENSAJE_CHAT.ID.eq(DENUNCIA_MENSAJE.MENSAJE_CHAT_ID));
    }

    private static DenunciaDelChat aDominio(Record r) {
        return new DenunciaDelChat(
                r.get(DENUNCIA_MENSAJE.ID),
                r.get(DENUNCIA_MENSAJE.MENSAJE_CHAT_ID),
                r.get(MENSAJE_CHAT.CONVERSACION_ID),
                r.get(DENUNCIA_MENSAJE.DENUNCIADA_POR),
                r.get(DENUNCIA_MENSAJE.MOTIVO),
                r.get(DENUNCIA_MENSAJE.DETALLE),
                r.get(DENUNCIA_MENSAJE.ESTADO),
                r.get(DENUNCIA_MENSAJE.CREADA_EN),
                r.get(DENUNCIA_MENSAJE.RESUELTA_EN));
    }
}
