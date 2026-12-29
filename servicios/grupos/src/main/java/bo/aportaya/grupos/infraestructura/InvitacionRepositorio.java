package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.INVITACION;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;

import bo.aportaya.grupos.dominio.InvitacionRegistrada;
import bo.aportaya.grupos.dominio.InvitacionVigente;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Invitaciones a un grupo, con su token de un solo uso. */
@Component
public class InvitacionRepositorio {

    public boolean hayCuposLibres(DSLContext dsl, UUID grupoId) {
        return dsl.fetchCount(CUPO, CUPO.GRUPO_ID.eq(grupoId).and(CUPO.ESTADO.eq("LIBRE"))) > 0;
    }

    /** Invita quien administra ESE grupo: ser integrante, o administrar otro, no alcanza. */
    public boolean emisorHabilitado(DSLContext dsl, UUID grupoId, UUID emisorId) {
        return dsl.fetchExists(dsl.selectFrom(PARTICIPANTE)
                .where(PARTICIPANTE.GRUPO_ID.eq(grupoId))
                .and(PARTICIPANTE.USUARIO_ID.eq(emisorId))
                .and(PARTICIPANTE.ES_ORGANIZADOR.isTrue())
                .and(PARTICIPANTE.ESTADO.in("ACTIVO", "ACEPTADO_PENDIENTE_FIRMA")));
    }

    public UUID crear(
            DSLContext dsl,
            UUID grupoId,
            String telefono,
            String nombreSugerido,
            UUID emisorId,
            UUID tokenId,
            String canal,
            OffsetDateTime enviadaEn,
            OffsetDateTime expiraEn) {
        return dsl.insertInto(INVITACION)
                .set(INVITACION.GRUPO_ID, grupoId)
                .set(INVITACION.TELEFONO_INVITADO, telefono)
                .set(INVITACION.NOMBRE_SUGERIDO, nombreSugerido)
                .set(INVITACION.EMISOR_ID, emisorId)
                .set(INVITACION.TOKEN_ID, tokenId)
                .set(INVITACION.CANAL, canal)
                .set(INVITACION.ESTADO, "ENVIADA")
                .set(INVITACION.ENVIOS_REALIZADOS, (short) 1)
                .set(INVITACION.FECHA_ENVIO, enviadaEn)
                .set(INVITACION.FECHA_EXPIRACION, expiraEn)
                .returning(INVITACION.ID)
                .fetchOne(INVITACION.ID);
    }

    /**
     * Pasa a EXPIRADA las invitaciones vencidas de ese destinatario en el grupo. Sin esto una
     * invitacion vencida seguiria ENVIADA y el indice de unicidad bloquearia para siempre
     * emitir otra al mismo numero.
     */
    public int expirarVencidas(DSLContext dsl, UUID grupoId, String telefono, OffsetDateTime ahora) {
        return dsl.update(INVITACION)
                .set(INVITACION.ESTADO, "EXPIRADA")
                .where(INVITACION.GRUPO_ID.eq(grupoId))
                .and(INVITACION.TELEFONO_INVITADO.eq(telefono))
                .and(INVITACION.ESTADO.eq("ENVIADA"))
                .and(INVITACION.FECHA_EXPIRACION.le(ahora))
                .execute();
    }

    /** Si ya hay una invitacion viva (ENVIADA y sin vencer) para ese numero en ese grupo. */
    public boolean hayVigente(DSLContext dsl, UUID grupoId, String telefono, OffsetDateTime ahora) {
        return dsl.fetchExists(dsl.selectFrom(INVITACION)
                .where(INVITACION.GRUPO_ID.eq(grupoId))
                .and(INVITACION.TELEFONO_INVITADO.eq(telefono))
                .and(INVITACION.ESTADO.eq("ENVIADA"))
                .and(INVITACION.FECHA_EXPIRACION.gt(ahora)));
    }

    /** Las vivas que emitio esa persona en ese grupo, las mas nuevas primero. */
    public List<InvitacionVigente> vigentesDe(
            DSLContext dsl, UUID grupoId, UUID emisorId, OffsetDateTime ahora, int limite) {
        return dsl.selectFrom(INVITACION)
                .where(INVITACION.GRUPO_ID.eq(grupoId))
                .and(INVITACION.EMISOR_ID.eq(emisorId))
                .and(INVITACION.ESTADO.eq("ENVIADA"))
                .and(INVITACION.FECHA_EXPIRACION.gt(ahora))
                .orderBy(INVITACION.FECHA_ENVIO.desc(), INVITACION.ID)
                .limit(limite)
                .fetch(f -> new InvitacionVigente(
                        f.getId(),
                        f.getTelefonoInvitado(),
                        f.getNombreSugerido(),
                        f.getCanal(),
                        f.getFechaEnvio(),
                        f.getFechaExpiracion()));
    }

    /** Revoca solo si sigue ENVIADA; cero filas significa que ya no era revocable. */
    public int revocar(DSLContext dsl, UUID invitacionId, OffsetDateTime ahora) {
        return dsl.update(INVITACION)
                .set(INVITACION.ESTADO, "REVOCADA")
                .set(INVITACION.FECHA_RESPUESTA, ahora)
                .where(INVITACION.ID.eq(invitacionId))
                .and(INVITACION.ESTADO.eq("ENVIADA"))
                .execute();
    }

    public Optional<InvitacionRegistrada> porId(DSLContext dsl, UUID invitacionId) {
        Record fila = dsl.select(
                        INVITACION.ESTADO,
                        INVITACION.ENVIOS_REALIZADOS,
                        INVITACION.GRUPO_ID,
                        INVITACION.FECHA_EXPIRACION,
                        INVITACION.TOKEN_ID,
                        INVITACION.EMISOR_ID)
                .from(INVITACION)
                .where(INVITACION.ID.eq(invitacionId))
                .fetchOne();
        return fila == null
                ? Optional.empty()
                : Optional.of(new InvitacionRegistrada(
                        fila.get(INVITACION.ESTADO),
                        fila.get(INVITACION.ENVIOS_REALIZADOS),
                        fila.get(INVITACION.GRUPO_ID),
                        fila.get(INVITACION.FECHA_EXPIRACION),
                        fila.get(INVITACION.TOKEN_ID),
                        fila.get(INVITACION.EMISOR_ID)));
    }

    /**
     * Acepta la invitacion, y solo si sigue {@code ENVIADA}.
     *
     * <p>El {@code WHERE estado = 'ENVIADA'} es lo que hace el token de un solo uso:
     * la segunda vez actualiza cero filas. Comprobarlo antes con un {@code SELECT}
     * dejaria pasar dos aceptaciones simultaneas.
     */
    public int aceptar(
            DSLContext dsl,
            UUID invitacionId,
            UUID tokenId,
            UUID grupoId,
            OffsetDateTime ahora,
            OffsetDateTime consumidoEn) {
        return dsl.update(INVITACION)
                .set(INVITACION.ESTADO, "ACEPTADA")
                .set(INVITACION.FECHA_RESPUESTA, ahora)
                .where(INVITACION.ID.eq(invitacionId))
                .and(INVITACION.TOKEN_ID.eq(tokenId))
                .and(INVITACION.GRUPO_ID.eq(grupoId))
                .and(INVITACION.FECHA_EXPIRACION.gt(consumidoEn))
                .and(INVITACION.ESTADO.eq("ENVIADA"))
                .execute();
    }

    public int reenviar(DSLContext dsl, UUID invitacionId) {
        return dsl.update(INVITACION)
                .set(INVITACION.ENVIOS_REALIZADOS, INVITACION.ENVIOS_REALIZADOS.plus((short) 1))
                .where(INVITACION.ID.eq(invitacionId))
                .execute();
    }
}
