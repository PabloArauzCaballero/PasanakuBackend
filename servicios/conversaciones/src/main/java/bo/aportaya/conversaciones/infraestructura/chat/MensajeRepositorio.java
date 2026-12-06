package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.DENUNCIA_MENSAJE;
import static bo.aportaya.conversaciones.generado.Tables.EVENTO_CONVERSACION;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_CHAT;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_OCULTO;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ContenidoDeMensaje;
import bo.aportaya.conversaciones.dominio.chat.MensajeDelChat;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SelectOnConditionStep;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Los mensajes (CU-152, 157, 158 y la retencion). El contenido no se edita (R-CHT-01): solo cambian la moderacion,
 * el borrado para todos (una vez) y la purga; cada UPDATE lleva su precondicion (regla 96.3.2).
 */
@Repository
public class MensajeRepositorio {

    private static final Field<Long> VERSION =
            DSL.coalesce(EVENTO_CONVERSACION.VERSION, DSL.val(1L)).as("version_nuevo");

    public Optional<MensajeDelChat> porAutorYIdCliente(DSLContext dsl, UUID autor, UUID idCliente) {
        return base(dsl)
                .where(MENSAJE_CHAT.AUTOR_ID.eq(autor).and(MENSAJE_CHAT.ID_CLIENTE.eq(idCliente)))
                .fetchOptional()
                .map(MensajeRepositorio::aDominio);
    }

    public Optional<MensajeDelChat> ver(DSLContext dsl, UUID conversacion, UUID mensaje) {
        return base(dsl)
                .where(MENSAJE_CHAT.ID.eq(mensaje).and(MENSAJE_CHAT.CONVERSACION_ID.eq(conversacion)))
                .fetchOptional()
                .map(MensajeRepositorio::aDominio);
    }

    public void insertar(
            DSLContext dsl,
            UUID id,
            UUID conversacion,
            long secuencia,
            UUID autor,
            Lado lado,
            UUID idCliente,
            ContenidoDeMensaje contenido,
            OffsetDateTime retenerHasta,
            OffsetDateTime ahora) {
        dsl.insertInto(MENSAJE_CHAT)
                .set(MENSAJE_CHAT.ID, id)
                .set(MENSAJE_CHAT.CONVERSACION_ID, conversacion)
                .set(MENSAJE_CHAT.SECUENCIA, secuencia)
                .set(MENSAJE_CHAT.AUTOR_ID, autor)
                .set(MENSAJE_CHAT.LADO, lado.name())
                .set(MENSAJE_CHAT.ID_CLIENTE, idCliente)
                .set(MENSAJE_CHAT.TIPO, contenido.tipo())
                .set(MENSAJE_CHAT.TEXTO, contenido.texto())
                .set(MENSAJE_CHAT.LATITUD, contenido.latitud())
                .set(MENSAJE_CHAT.LONGITUD, contenido.longitud())
                .set(MENSAJE_CHAT.ETIQUETA_UBICACION, contenido.etiqueta())
                .set(MENSAJE_CHAT.ESTADO_MODERACION, "VISIBLE")
                .set(MENSAJE_CHAT.RETENER_HASTA, retenerHasta)
                .set(MENSAJE_CHAT.ENVIADO_EN, ahora)
                .execute();
    }

    /**
     * Una pagina por secuencia, ascendente. Sin limites: los ultimos. {@code antes}: hacia atras; {@code despues}: hacia
     * adelante. Los ocultos por la persona (borrar para mi) no salen.
     */
    public List<MensajeDelChat> pagina(
            DSLContext dsl, UUID conversacion, UUID usuario, Long antes, Long despues, int limite) {
        Condition c = MENSAJE_CHAT
                .CONVERSACION_ID
                .eq(conversacion)
                .andNotExists(DSL.selectOne()
                        .from(MENSAJE_OCULTO)
                        .where(MENSAJE_OCULTO.MENSAJE_CHAT_ID.eq(MENSAJE_CHAT.ID))
                        .and(MENSAJE_OCULTO.USUARIO_ID.eq(usuario)));
        if (despues != null) {
            return base(dsl)
                    .where(c.and(MENSAJE_CHAT.SECUENCIA.gt(despues)))
                    .orderBy(MENSAJE_CHAT.SECUENCIA.asc())
                    .limit(limite)
                    .fetch()
                    .map(MensajeRepositorio::aDominio);
        }
        if (antes != null) {
            c = c.and(MENSAJE_CHAT.SECUENCIA.lt(antes));
        }
        var desc = base(dsl)
                .where(c)
                .orderBy(MENSAJE_CHAT.SECUENCIA.desc())
                .limit(limite)
                .fetch()
                .map(MensajeRepositorio::aDominio);
        return desc.reversed();
    }

    /** Hasta dos mensajes antes y dos despues del indicado (contexto de moderacion, CU-158). */
    public List<MensajeDelChat> alrededor(DSLContext dsl, UUID conversacion, long secuencia, int radio) {
        return base(dsl)
                .where(MENSAJE_CHAT.CONVERSACION_ID.eq(conversacion))
                .and(MENSAJE_CHAT.SECUENCIA.between(secuencia - radio, secuencia + radio))
                .and(MENSAJE_CHAT.SECUENCIA.ne(secuencia))
                .orderBy(MENSAJE_CHAT.SECUENCIA.asc())
                .fetch()
                .map(MensajeRepositorio::aDominio);
    }

    public boolean hayAntesDe(DSLContext dsl, UUID conversacion, long secuencia) {
        return dsl.fetchExists(
                MENSAJE_CHAT, MENSAJE_CHAT.CONVERSACION_ID.eq(conversacion).and(MENSAJE_CHAT.SECUENCIA.lt(secuencia)));
    }

    /** Mensajes de la persona desde un instante, y el mas viejo de ellos (limite de envio, C8). */
    public List<OffsetDateTime> enviadosDesde(DSLContext dsl, UUID autor, OffsetDateTime desde) {
        return dsl.select(MENSAJE_CHAT.ENVIADO_EN)
                .from(MENSAJE_CHAT)
                .where(MENSAJE_CHAT.AUTOR_ID.eq(autor).and(MENSAJE_CHAT.ENVIADO_EN.gt(desde)))
                .and(MENSAJE_CHAT.TIPO.ne("SISTEMA"))
                .orderBy(MENSAJE_CHAT.ENVIADO_EN.asc())
                .fetch(MENSAJE_CHAT.ENVIADO_EN);
    }

    /** Borrar para mi (CU-157): idempotente por la unicidad (mensaje, usuario). */
    public boolean ocultar(DSLContext dsl, UUID mensaje, UUID usuario, OffsetDateTime ahora) {
        return dsl.insertInto(MENSAJE_OCULTO)
                        .set(MENSAJE_OCULTO.ID, UUID.randomUUID())
                        .set(MENSAJE_OCULTO.MENSAJE_CHAT_ID, mensaje)
                        .set(MENSAJE_OCULTO.USUARIO_ID, usuario)
                        .set(MENSAJE_OCULTO.OCULTADO_EN, ahora)
                        .onConflict(MENSAJE_OCULTO.MENSAJE_CHAT_ID, MENSAJE_OCULTO.USUARIO_ID)
                        .doNothing()
                        .execute()
                == 1;
    }

    /** Borrar para todos (CU-157 3): la precondicion completa va en la escritura. */
    public boolean borrarParaTodos(
            DSLContext dsl, UUID mensaje, UUID autor, OffsetDateTime desde, OffsetDateTime ahora) {
        return dsl.update(MENSAJE_CHAT)
                        .set(MENSAJE_CHAT.BORRADO_PARA_TODOS_EN, ahora)
                        .where(MENSAJE_CHAT.ID.eq(mensaje))
                        .and(MENSAJE_CHAT.AUTOR_ID.eq(autor))
                        .and(MENSAJE_CHAT.BORRADO_PARA_TODOS_EN.isNull())
                        .and(MENSAJE_CHAT.ESTADO_MODERACION.eq("VISIBLE"))
                        .and(MENSAJE_CHAT.ENVIADO_EN.gt(desde))
                        .execute()
                == 1;
    }

    /** CU-158: cambia la moderacion solo desde el estado esperado. */
    public boolean moderar(DSLContext dsl, UUID mensaje, String desde, String hacia) {
        return dsl.update(MENSAJE_CHAT)
                        .set(MENSAJE_CHAT.ESTADO_MODERACION, hacia)
                        .where(MENSAJE_CHAT.ID.eq(mensaje).and(MENSAJE_CHAT.ESTADO_MODERACION.eq(desde)))
                        .execute()
                == 1;
    }

    /** Retencion (R-CHT-01): los vencidos sin purgar y sin denuncia abierta, por lotes. */
    public List<UUID> vencidos(DSLContext dsl, OffsetDateTime ahora, int lote) {
        return dsl.select(MENSAJE_CHAT.ID)
                .from(MENSAJE_CHAT)
                .where(MENSAJE_CHAT.RETENER_HASTA.le(ahora))
                .and(MENSAJE_CHAT.CONTENIDO_PURGADO_EN.isNull())
                .and(MENSAJE_CHAT.ESTADO_MODERACION.ne("EN_REVISION"))
                .orderBy(MENSAJE_CHAT.RETENER_HASTA.asc(), MENSAJE_CHAT.ID.asc())
                .limit(lote)
                .fetch(MENSAJE_CHAT.ID);
    }

    /**
     * Vacia el contenido y deja la fila (R-CHT-01, D16). La base exige el vencimiento y que no haya denuncia; la
     * precondicion va tambien en la ESCRITURA (regla 96.3.2, R0 H-8): si una denuncia entra entre {@link #vencidos} y
     * aca, devuelve {@code false} en vez de que el trigger aborte la corrida de retencion entera.
     * {@code estado_moderacion} es columna de la fila, asi que se re-evalua tambien contra la version que deja la
     * denuncia concurrente al confirmar.
     */
    public boolean purgar(DSLContext dsl, UUID mensaje, OffsetDateTime ahora) {
        return dsl.update(MENSAJE_CHAT)
                        .setNull(MENSAJE_CHAT.TEXTO)
                        .setNull(MENSAJE_CHAT.LATITUD)
                        .setNull(MENSAJE_CHAT.LONGITUD)
                        .setNull(MENSAJE_CHAT.ETIQUETA_UBICACION)
                        .set(MENSAJE_CHAT.CONTENIDO_PURGADO_EN, ahora)
                        .where(MENSAJE_CHAT.ID.eq(mensaje))
                        .and(MENSAJE_CHAT.CONTENIDO_PURGADO_EN.isNull())
                        .and(MENSAJE_CHAT.RETENER_HASTA.le(ahora))
                        .and(MENSAJE_CHAT.ESTADO_MODERACION.ne("EN_REVISION"))
                        .andNotExists(DSL.selectOne()
                                .from(DENUNCIA_MENSAJE)
                                .where(DENUNCIA_MENSAJE.MENSAJE_CHAT_ID.eq(MENSAJE_CHAT.ID))
                                .and(DENUNCIA_MENSAJE.ESTADO.eq("ABIERTA")))
                        .execute()
                == 1;
    }

    private static SelectOnConditionStep<Record> base(DSLContext dsl) {
        return dsl.select(MENSAJE_CHAT.fields())
                .select(VERSION)
                .from(MENSAJE_CHAT)
                .leftJoin(EVENTO_CONVERSACION)
                .on(EVENTO_CONVERSACION.MENSAJE_CHAT_ID.eq(MENSAJE_CHAT.ID))
                .and(EVENTO_CONVERSACION.TIPO.eq("MENSAJE_NUEVO"));
    }

    static MensajeDelChat aDominio(Record r) {
        return new MensajeDelChat(
                r.get(MENSAJE_CHAT.ID),
                r.get(MENSAJE_CHAT.CONVERSACION_ID),
                r.get(MENSAJE_CHAT.SECUENCIA),
                r.get(VERSION),
                r.get(MENSAJE_CHAT.AUTOR_ID),
                Lado.valueOf(r.get(MENSAJE_CHAT.LADO)),
                r.get(MENSAJE_CHAT.ID_CLIENTE),
                r.get(MENSAJE_CHAT.TIPO),
                r.get(MENSAJE_CHAT.TEXTO),
                r.get(MENSAJE_CHAT.LATITUD),
                r.get(MENSAJE_CHAT.LONGITUD),
                r.get(MENSAJE_CHAT.ETIQUETA_UBICACION),
                r.get(MENSAJE_CHAT.ESTADO_MODERACION),
                r.get(MENSAJE_CHAT.BORRADO_PARA_TODOS_EN),
                r.get(MENSAJE_CHAT.CONTENIDO_PURGADO_EN),
                r.get(MENSAJE_CHAT.ENVIADO_EN));
    }
}
