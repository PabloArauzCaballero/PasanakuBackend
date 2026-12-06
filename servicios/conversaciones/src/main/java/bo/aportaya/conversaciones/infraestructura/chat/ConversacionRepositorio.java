package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.CONVERSACION;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_CHAT;
import static bo.aportaya.conversaciones.generado.Tables.PARTICIPANTE_CONVERSACION;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.ConversacionDelChat;
import bo.aportaya.conversaciones.generado.tables.records.ConversacionRecord;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * La conversacion y sus contadores (CU-151, 152, 155, 156). Toda escritura lleva la precondicion en el UPDATE (regla
 * 96.3.2); la secuencia y la version solo avanzan con la fila bloqueada (R-CHT-04, ADR-071).
 */
@Repository
public class ConversacionRepositorio {

    /** Orden de las listas: el ultimo mensaje, o la creacion si todavia no hay ninguno. */
    static final Field<OffsetDateTime> ORDEN = DSL.coalesce(CONVERSACION.ULTIMO_MENSAJE_EN, CONVERSACION.CREADA_EN);

    /** Crea la conversacion del par si no existe. La unicidad la da la base (uq cliente+socio), no un SELECT previo. */
    public boolean crearSiNoExiste(
            DSLContext dsl, UUID cliente, UUID socio, UUID publicacion, String nombreSocio, OffsetDateTime ahora) {
        return dsl.insertInto(CONVERSACION)
                        .set(CONVERSACION.ID, UUID.randomUUID())
                        .set(CONVERSACION.CLIENTE_ID, cliente)
                        .set(CONVERSACION.SOCIO_COMERCIAL_ID, socio)
                        .set(CONVERSACION.PUBLICACION_ORIGEN_ID, publicacion)
                        .set(CONVERSACION.NOMBRE_SOCIO, nombreSocio)
                        .set(CONVERSACION.ESTADO, "ACTIVA")
                        .set(CONVERSACION.ULTIMA_SECUENCIA, 0L)
                        .set(CONVERSACION.ULTIMA_VERSION, 0L)
                        .set(CONVERSACION.CREADA_EN, ahora)
                        .onConflict(CONVERSACION.CLIENTE_ID, CONVERSACION.SOCIO_COMERCIAL_ID)
                        .doNothing()
                        .execute()
                == 1;
    }

    public Optional<ConversacionDelChat> delPar(DSLContext dsl, UUID cliente, UUID socio) {
        return dsl.selectFrom(CONVERSACION)
                .where(CONVERSACION.CLIENTE_ID.eq(cliente).and(CONVERSACION.SOCIO_COMERCIAL_ID.eq(socio)))
                .fetchOptional()
                .map(ConversacionRepositorio::aDominio);
    }

    public Optional<ConversacionDelChat> ver(DSLContext dsl, UUID id) {
        return dsl.selectFrom(CONVERSACION)
                .where(CONVERSACION.ID.eq(id))
                .fetchOptional()
                .map(ConversacionRepositorio::aDominio);
    }

    /** {@code SELECT ... FOR UPDATE}: serializa los envios y los eventos de una misma conversacion. */
    public Optional<ConversacionDelChat> bloquear(DSLContext dsl, UUID id) {
        return dsl.selectFrom(CONVERSACION)
                .where(CONVERSACION.ID.eq(id))
                .forUpdate()
                .fetchOptional()
                .map(ConversacionRepositorio::aDominio);
    }

    /** Avanza la version (y la secuencia si hay mensaje nuevo). Solo con la fila bloqueada. */
    public void avanzar(DSLContext dsl, UUID id, long secuencia, long version, OffsetDateTime ultimoMensajeEn) {
        var cambio = dsl.update(CONVERSACION)
                .set(CONVERSACION.ULTIMA_SECUENCIA, secuencia)
                .set(CONVERSACION.ULTIMA_VERSION, version);
        if (ultimoMensajeEn != null) {
            cambio = cambio.set(CONVERSACION.ULTIMO_MENSAJE_EN, ultimoMensajeEn);
        }
        cambio.where(CONVERSACION.ID.eq(id).and(CONVERSACION.ULTIMA_VERSION.lt(version)))
                .execute();
    }

    /** CU-156: marca el bloqueo del lado; idempotente (solo si no estaba). */
    public boolean marcarBloqueo(DSLContext dsl, UUID id, Lado lado, OffsetDateTime ahora) {
        var campo = campoDeBloqueo(lado);
        return dsl.update(CONVERSACION)
                        .set(campo, ahora)
                        .where(CONVERSACION.ID.eq(id).and(campo.isNull()))
                        .execute()
                == 1;
    }

    /** CU-156: levanta el bloqueo propio; idempotente. */
    public boolean levantarBloqueo(DSLContext dsl, UUID id, Lado lado) {
        var campo = campoDeBloqueo(lado);
        return dsl.update(CONVERSACION)
                        .setNull(campo)
                        .where(CONVERSACION.ID.eq(id).and(campo.isNotNull()))
                        .execute()
                == 1;
    }

    /** CU-155: mueve a una carpeta (o la saca). R-CHT-06 lo vuelve a exigir en la base. */
    public boolean moverACarpeta(DSLContext dsl, UUID id, UUID carpeta) {
        return dsl.update(CONVERSACION)
                        .set(CONVERSACION.CARPETA_CHAT_ID, carpeta)
                        .where(CONVERSACION.ID.eq(id).and(CONVERSACION.CARPETA_CHAT_ID.isDistinctFrom(carpeta)))
                        .execute()
                == 1;
    }

    /** CU-155: al desactivar una carpeta, sus conversaciones quedan sin carpeta. */
    public void vaciarCarpeta(DSLContext dsl, UUID carpeta) {
        dsl.update(CONVERSACION)
                .setNull(CONVERSACION.CARPETA_CHAT_ID)
                .where(CONVERSACION.CARPETA_CHAT_ID.eq(carpeta))
                .execute();
    }

    /** Las del cliente, por (orden DESC, id DESC) con cursor de busqueda (regla 96.6.2). */
    public List<ConversacionDelChat> delCliente(
            DSLContext dsl, UUID cliente, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        return pagina(dsl, CONVERSACION.CLIENTE_ID.eq(cliente), antesDe, antesDeId, limite);
    }

    /**
     * La bandeja del socio. {@code carpeta}: vacio = todas; {@code SIN_CARPETA}; o un id. {@code noLeidasDe}: si no es
     * nulo, solo las que tienen mensajes del cliente despues de la lectura de esa persona.
     */
    public List<ConversacionDelChat> delSocio(
            DSLContext dsl,
            UUID socio,
            Optional<UUID> carpeta,
            boolean sinCarpeta,
            UUID noLeidasDe,
            OffsetDateTime antesDe,
            UUID antesDeId,
            int limite) {
        Condition c = CONVERSACION.SOCIO_COMERCIAL_ID.eq(socio);
        if (sinCarpeta) {
            c = c.and(CONVERSACION.CARPETA_CHAT_ID.isNull());
        } else if (carpeta.isPresent()) {
            c = c.and(CONVERSACION.CARPETA_CHAT_ID.eq(carpeta.get()));
        }
        if (noLeidasDe != null) {
            c = c.and(DSL.exists(DSL.selectOne()
                    .from(MENSAJE_CHAT)
                    .where(MENSAJE_CHAT.CONVERSACION_ID.eq(CONVERSACION.ID))
                    .and(MENSAJE_CHAT.LADO.eq(Lado.CLIENTE.name()))
                    .and(MENSAJE_CHAT.SECUENCIA.gt(DSL.coalesce(
                            DSL.field(DSL.select(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_LEIDA)
                                    .from(PARTICIPANTE_CONVERSACION)
                                    .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(CONVERSACION.ID))
                                    .and(PARTICIPANTE_CONVERSACION.USUARIO_ID.eq(noLeidasDe))),
                            DSL.inline(0L))))));
        }
        return pagina(dsl, c, antesDe, antesDeId, limite);
    }

    private List<ConversacionDelChat> pagina(
            DSLContext dsl, Condition filtro, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        Condition c = filtro;
        if (antesDe != null && antesDeId != null) {
            c = c.and(DSL.row(ORDEN, CONVERSACION.ID).lt(antesDe, antesDeId));
        }
        return dsl.selectFrom(CONVERSACION)
                .where(c)
                .orderBy(ORDEN.desc(), CONVERSACION.ID.desc())
                .limit(limite)
                .fetch()
                .map(ConversacionRepositorio::aDominio);
    }

    private static org.jooq.TableField<ConversacionRecord, OffsetDateTime> campoDeBloqueo(Lado lado) {
        return lado == Lado.CLIENTE ? CONVERSACION.BLOQUEADA_POR_CLIENTE_EN : CONVERSACION.BLOQUEADA_POR_SOCIO_EN;
    }

    static ConversacionDelChat aDominio(ConversacionRecord r) {
        return new ConversacionDelChat(
                r.getId(),
                r.getClienteId(),
                r.getSocioComercialId(),
                r.getPublicacionOrigenId(),
                r.getNombreSocio(),
                r.getEstado(),
                r.getCarpetaChatId(),
                r.getBloqueadaPorClienteEn(),
                r.getBloqueadaPorSocioEn(),
                r.getUltimaSecuencia(),
                r.getUltimaVersion(),
                r.getUltimoMensajeEn(),
                r.getCreadaEn());
    }
}
