package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.CARPETA_CHAT;
import static bo.aportaya.conversaciones.generado.Tables.CONVERSACION;
import static bo.aportaya.conversaciones.generado.Tables.MENSAJE_CHAT;
import static bo.aportaya.conversaciones.generado.Tables.PARTICIPANTE_CONVERSACION;

import bo.aportaya.conversaciones.dominio.Lado;
import bo.aportaya.conversaciones.dominio.chat.CarpetaDelChat;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Las carpetas de la bandeja del socio (CU-155). La unicidad (socio, nombre) la da la base aun para las desactivadas:
 * crear con el nombre de una desactivada la reactiva (L1-A4). R-CHT-06: una carpeta no cambia de socio.
 */
@Repository
public class CarpetaRepositorio {

    public int activas(DSLContext dsl, UUID socio) {
        return dsl.fetchCount(
                CARPETA_CHAT, CARPETA_CHAT.SOCIO_COMERCIAL_ID.eq(socio).and(CARPETA_CHAT.ACTIVA.isTrue()));
    }

    /**
     * Crea la carpeta, o reactiva una desactivada con el mismo nombre. Vacio si ya hay una ACTIVA con ese nombre
     * (409 AP-CU155-01): la precondicion va en el {@code ON CONFLICT ... WHERE}.
     */
    public Optional<UUID> crear(
            DSLContext dsl, UUID socio, String nombre, int orden, UUID creadaPor, OffsetDateTime ahora) {
        return dsl.insertInto(CARPETA_CHAT)
                .set(CARPETA_CHAT.ID, UUID.randomUUID())
                .set(CARPETA_CHAT.SOCIO_COMERCIAL_ID, socio)
                .set(CARPETA_CHAT.NOMBRE, nombre)
                .set(CARPETA_CHAT.ORDEN, (short) orden)
                .set(CARPETA_CHAT.ACTIVA, true)
                .set(CARPETA_CHAT.CREADA_POR, creadaPor)
                .set(CARPETA_CHAT.CREADA_EN, ahora)
                .onConflict(CARPETA_CHAT.SOCIO_COMERCIAL_ID, CARPETA_CHAT.NOMBRE)
                .doUpdate()
                .set(CARPETA_CHAT.ACTIVA, true)
                .set(CARPETA_CHAT.ORDEN, (short) orden)
                .where(CARPETA_CHAT.ACTIVA.isFalse())
                .returning(CARPETA_CHAT.ID)
                .fetchOptional()
                .map(r -> r.getId());
    }

    public Optional<CarpetaDelChat> ver(DSLContext dsl, UUID socio, UUID carpeta) {
        return dsl.selectFrom(CARPETA_CHAT)
                .where(CARPETA_CHAT.ID.eq(carpeta).and(CARPETA_CHAT.SOCIO_COMERCIAL_ID.eq(socio)))
                .fetchOptional()
                .map(r -> new CarpetaDelChat(
                        r.getId(), r.getSocioComercialId(), r.getNombre(), r.getOrden(), r.getActiva(), 0));
    }

    public boolean nombreOcupado(DSLContext dsl, UUID socio, String nombre, UUID salvo) {
        return dsl.fetchExists(
                CARPETA_CHAT,
                CARPETA_CHAT
                        .SOCIO_COMERCIAL_ID
                        .eq(socio)
                        .and(CARPETA_CHAT.NOMBRE.eq(nombre))
                        .and(CARPETA_CHAT.ID.ne(salvo)));
    }

    /** Cambia nombre u orden solo de una carpeta ACTIVA del socio. */
    public boolean editar(DSLContext dsl, UUID socio, UUID carpeta, String nombre, Integer orden) {
        var cambio = dsl.update(CARPETA_CHAT).set(CARPETA_CHAT.ACTIVA, true);
        if (nombre != null) {
            cambio = cambio.set(CARPETA_CHAT.NOMBRE, nombre);
        }
        if (orden != null) {
            cambio = cambio.set(CARPETA_CHAT.ORDEN, orden.shortValue());
        }
        return cambio.where(CARPETA_CHAT.ID.eq(carpeta))
                        .and(CARPETA_CHAT.SOCIO_COMERCIAL_ID.eq(socio))
                        .and(CARPETA_CHAT.ACTIVA.isTrue())
                        .execute()
                == 1;
    }

    public boolean desactivar(DSLContext dsl, UUID socio, UUID carpeta) {
        return dsl.update(CARPETA_CHAT)
                        .set(CARPETA_CHAT.ACTIVA, false)
                        .where(CARPETA_CHAT.ID.eq(carpeta))
                        .and(CARPETA_CHAT.SOCIO_COMERCIAL_ID.eq(socio))
                        .and(CARPETA_CHAT.ACTIVA.isTrue())
                        .execute()
                == 1;
    }

    /** Las activas por orden, con cuantas conversaciones tienen mensajes del cliente sin leer por la persona. */
    public List<CarpetaDelChat> activasConNoLeidas(DSLContext dsl, UUID socio, UUID lector) {
        var leida = DSL.coalesce(
                DSL.field(DSL.select(PARTICIPANTE_CONVERSACION.ULTIMA_SECUENCIA_LEIDA)
                        .from(PARTICIPANTE_CONVERSACION)
                        .where(PARTICIPANTE_CONVERSACION.CONVERSACION_ID.eq(CONVERSACION.ID))
                        .and(PARTICIPANTE_CONVERSACION.USUARIO_ID.eq(lector))),
                DSL.inline(0L));
        var noLeidas = DSL.field(DSL.selectCount()
                .from(CONVERSACION)
                .where(CONVERSACION.CARPETA_CHAT_ID.eq(CARPETA_CHAT.ID))
                .andExists(DSL.selectOne()
                        .from(MENSAJE_CHAT)
                        .where(MENSAJE_CHAT.CONVERSACION_ID.eq(CONVERSACION.ID))
                        .and(MENSAJE_CHAT.LADO.eq(Lado.CLIENTE.name()))
                        .and(MENSAJE_CHAT.SECUENCIA.gt(leida))));
        return dsl.select(CARPETA_CHAT.fields())
                .select(noLeidas.as("no_leidas"))
                .from(CARPETA_CHAT)
                .where(CARPETA_CHAT.SOCIO_COMERCIAL_ID.eq(socio).and(CARPETA_CHAT.ACTIVA.isTrue()))
                .orderBy(CARPETA_CHAT.ORDEN.asc(), CARPETA_CHAT.NOMBRE.asc(), CARPETA_CHAT.ID.asc())
                .fetch(r -> new CarpetaDelChat(
                        r.get(CARPETA_CHAT.ID),
                        socio,
                        r.get(CARPETA_CHAT.NOMBRE),
                        r.get(CARPETA_CHAT.ORDEN),
                        true,
                        r.get("no_leidas", Integer.class)));
    }
}
