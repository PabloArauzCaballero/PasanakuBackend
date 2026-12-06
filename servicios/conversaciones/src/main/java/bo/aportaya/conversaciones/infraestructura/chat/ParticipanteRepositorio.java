package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_CHAT;
import static bo.aportaya.conversaciones.generado.Tables.PARTICIPANTE_CONVERSACION;
import static bo.aportaya.conversaciones.generado.Tables.PREFERENCIA_CHAT;

import bo.aportaya.conversaciones.dominio.Lado;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * La posicion y las preferencias de cada persona en una conversacion (CU-153, CU-156) y su visto global. La fila del
 * participante nace la primera vez que la persona actua en la conversacion; las posiciones solo avanzan (R-CHT-04).
 */
@Repository
public class ParticipanteRepositorio {

    /** La fila de la persona en la conversacion, con su lado. */
    public record Participacion(
            UUID usuarioId,
            Lado lado,
            OffsetDateTime silenciadaHasta,
            boolean vistoDesactivado,
            long ultimaEntregada,
            long ultimaLeida) {}

    /** Lo que el otro lado vio de mis mensajes y si alguien apago el visto (C3: reciproco). */
    public record Lectura(long entregadaPorElOtro, long leidaPorElOtro, boolean vistoApagado) {}

    public void asegurar(DSLContext dsl, UUID conversacion, UUID usuario, Lado lado, OffsetDateTime ahora) {
        dsl.insertInto(PARTICIPANTE_CONVERSACION)
                .set(PARTICIPANTE_CONVERSACION.ID, UUID.randomUUID())
                .set(PARTICIPANTE_CONVERSACION.CONVERSACION_ID, conversacion)
                .set(PARTICIPANTE_CONVERSACION.USUARIO_ID, usuario)
                .set(PARTICIPANTE_CONVERSACION.LADO, lado.name())
                .set(PARTICIPANTE_CONVERSACION.VISTO_DESACTIVADO, false)
                .set(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_ENTREGADA, 0L)
                .set(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_LEIDA, 0L)
                .set(PARTICIPANTE_CONVERSACION.CREADO_EN, ahora)
                .set(PARTICIPANTE_CONVERSACION.ACTUALIZADO_EN, ahora)
                .onConflict(PARTICIPANTE_CONVERSACION.CONVERSACION_ID, PARTICIPANTE_CONVERSACION.USUARIO_ID)
                .doNothing()
                .execute();
    }

    public Optional<Participacion> ver(DSLContext dsl, UUID conversacion, UUID usuario) {
        return dsl.selectFrom(PARTICIPANTE_CONVERSACION)
                .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(conversacion))
                .and(PARTICIPANTE_CONVERSACION.USUARIO_ID.eq(usuario))
                .fetchOptional()
                .map(r -> new Participacion(
                        r.getUsuarioId(),
                        Lado.valueOf(r.getLado()),
                        r.getSilenciadaHasta(),
                        Boolean.TRUE.equals(r.getVistoDesactivado()),
                        r.getUltimaSecuenciaEntregada(),
                        r.getUltimaSecuenciaLeida()));
    }

    /** CU-156: silencio y visto de la persona. Los nulos no cambian ese campo. */
    public void cambiarPreferencias(
            DSLContext dsl,
            UUID conversacion,
            UUID usuario,
            boolean cambiaSilencio,
            OffsetDateTime silenciadaHasta,
            Boolean vistoDesactivado,
            OffsetDateTime ahora) {
        var cambio = dsl.update(PARTICIPANTE_CONVERSACION).set(PARTICIPANTE_CONVERSACION.ACTUALIZADO_EN, ahora);
        if (cambiaSilencio) {
            cambio = cambio.set(PARTICIPANTE_CONVERSACION.SILENCIADA_HASTA, silenciadaHasta);
        }
        if (vistoDesactivado != null) {
            cambio = cambio.set(PARTICIPANTE_CONVERSACION.VISTO_DESACTIVADO, vistoDesactivado);
        }
        cambio.where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(conversacion))
                .and(PARTICIPANTE_CONVERSACION.USUARIO_ID.eq(usuario))
                .execute();
    }

    /** Mensajes del otro lado despues de la ultima lectura de la persona. */
    public int noLeidos(DSLContext dsl, UUID conversacion, UUID usuario, Lado miLado) {
        var leida = DSL.coalesce(
                DSL.field(DSL.select(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_LEIDA)
                        .from(PARTICIPANTE_CONVERSACION)
                        .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(conversacion))
                        .and(PARTICIPANTE_CONVERSACION.USUARIO_ID.eq(usuario))),
                DSL.inline(0L));
        return dsl.fetchCount(dsl.selectOne()
                .from(MENSAJE_CHAT)
                .where(MENSAJE_CHAT.CONVERSACION_ID.eq(conversacion))
                .and(MENSAJE_CHAT.LADO.eq(miLado.otro().name()))
                .and(MENSAJE_CHAT.SECUENCIA.gt(leida)));
    }

    /** Hasta donde el otro lado recibio y leyo, y si cualquiera de los dos apago el visto (C3). */
    public Lectura lecturaDelOtroLado(DSLContext dsl, UUID conversacion, Lado miLado) {
        var otro = dsl.select(
                        DSL.coalesce(DSL.max(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_ENTREGADA), DSL.val(0L)),
                        DSL.coalesce(DSL.max(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_LEIDA), DSL.val(0L)))
                .from(PARTICIPANTE_CONVERSACION)
                .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(conversacion))
                .and(PARTICIPANTE_CONVERSACION.LADO.eq(miLado.otro().name()))
                .fetchOne();
        boolean apagado = dsl.fetchExists(dsl.selectOne()
                .from(PARTICIPANTE_CONVERSACION)
                .leftJoin(PREFERENCIA_CHAT)
                .on(PREFERENCIA_CHAT.USUARIO_ID.eq(PARTICIPANTE_CONVERSACION.USUARIO_ID))
                .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(conversacion))
                .and(PARTICIPANTE_CONVERSACION
                        .VISTO_DESACTIVADO
                        .isTrue()
                        .or(PREFERENCIA_CHAT.VISTO_DESACTIVADO_GLOBAL.isTrue())));
        return new Lectura(otro.value1(), otro.value2(), apagado);
    }

    /** Los del lado indicado que no silenciaron la conversacion (para el aviso push, sin nombres ni texto). */
    public List<UUID> noSilenciados(
            DSLContext dsl, UUID conversacion, Lado lado, List<UUID> candidatos, OffsetDateTime ahora) {
        if (candidatos.isEmpty()) {
            return List.of();
        }
        var silenciados = dsl.select(PARTICIPANTE_CONVERSACION.USUARIO_ID)
                .from(PARTICIPANTE_CONVERSACION)
                .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(conversacion))
                .and(PARTICIPANTE_CONVERSACION.LADO.eq(lado.name()))
                .and(PARTICIPANTE_CONVERSACION.SILENCIADA_HASTA.gt(ahora))
                .fetch(PARTICIPANTE_CONVERSACION.USUARIO_ID);
        return candidatos.stream().filter(u -> !silenciados.contains(u)).toList();
    }

    public boolean vistoGlobalApagado(DSLContext dsl, UUID usuario) {
        return dsl.fetchExists(dsl.selectOne()
                .from(PREFERENCIA_CHAT)
                .where(PREFERENCIA_CHAT.USUARIO_ID.eq(usuario))
                .and(PREFERENCIA_CHAT.VISTO_DESACTIVADO_GLOBAL.isTrue()));
    }

    public void fijarVistoGlobal(DSLContext dsl, UUID usuario, boolean apagado, OffsetDateTime ahora) {
        dsl.insertInto(PREFERENCIA_CHAT)
                .set(PREFERENCIA_CHAT.ID, UUID.randomUUID())
                .set(PREFERENCIA_CHAT.USUARIO_ID, usuario)
                .set(PREFERENCIA_CHAT.VISTO_DESACTIVADO_GLOBAL, apagado)
                .set(PREFERENCIA_CHAT.ACTUALIZADO_EN, ahora)
                .onConflict(PREFERENCIA_CHAT.USUARIO_ID)
                .doUpdate()
                .set(PREFERENCIA_CHAT.VISTO_DESACTIVADO_GLOBAL, apagado)
                .set(PREFERENCIA_CHAT.ACTUALIZADO_EN, ahora)
                .execute();
    }
}
