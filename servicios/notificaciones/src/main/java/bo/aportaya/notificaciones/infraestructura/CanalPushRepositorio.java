package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/**
 * El canal {@code PUSH} de una persona en {@code notificaciones.canal_vinculado}: la misma tabla de la que el emisor de
 * push (CU-80/CU-83) lee el token del destinatario. No existe una tabla de dispositivos paralela.
 *
 * <p>Una sola fila {@code PUSH} activa por persona, porque el emisor la lee con {@code fetchOne}. El token es una
 * credencial de envio: ningun metodo de esta clase lo registra ni lo devuelve.
 */
@Component
public class CanalPushRepositorio {

    private static final Table<?> CANAL = DSL.table(DSL.name("notificaciones", "canal_vinculado"));
    private static final String PUSH = "PUSH";

    /** La fila de la persona para ese token, si existe. */
    public record Fila(UUID id, String estado) {}

    /**
     * Serializa a quienes tocan el mismo token o a la misma persona. Siempre en el mismo orden (token y despues
     * persona) para que dos transacciones no se esperen en cruz. El bloqueo se libera solo al terminar la transaccion.
     */
    public void bloquear(DSLContext dsl, UUID usuarioId, String token) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "canal-push-token:" + token);
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "canal-push-usuario:" + usuarioId);
    }

    /**
     * Traspaso de dispositivo: si el token estaba en la fila de OTRA persona (que no cerro sesion), pasa a esta. La
     * politica de fila no deja ver filas ajenas, por eso corre como sistema, y solo con la persona de la sesion como
     * destino. Devuelve cuantas filas cambiaron de dueno.
     */
    public int traspasar(DSLContext dsl, UUID usuarioId, String token, OffsetDateTime ahora) {
        return Datos.comoSistema(dsl, () -> dsl.update(CANAL)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("estado", String.class), "ACTIVO")
                .set(DSL.field("rebotes_consecutivos", Short.class), (short) 0)
                .set(DSL.field("verificado", Boolean.class), true)
                .set(DSL.field("verificado_en", OffsetDateTime.class), ahora)
                .setNull(DSL.field("opt_out_en", OffsetDateTime.class))
                .setNull(DSL.field("motivo_opt_out", String.class))
                .where(DSL.field("tipo", String.class).eq(PUSH))
                .and(DSL.field("identificador", String.class).eq(token))
                .and(DSL.field("usuario_id", UUID.class).ne(usuarioId))
                .execute());
    }

    /** ¿La persona pidio no recibir push? Eso sobrevive a un cambio de token. */
    public boolean bloqueadoPorLaPersona(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(CANAL)
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("tipo", String.class).eq(PUSH))
                .and(DSL.field("estado", String.class).eq("BLOQUEADO_POR_USUARIO")));
    }

    public Optional<Fila> delToken(DSLContext dsl, UUID usuarioId, String token) {
        Record fila = dsl.select(DSL.field("id", UUID.class), DSL.field("estado", String.class))
                .from(CANAL)
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("tipo", String.class).eq(PUSH))
                .and(DSL.field("identificador", String.class).eq(token))
                .fetchOne();
        return Optional.ofNullable(fila).map(f -> new Fila(f.get("id", UUID.class), f.get("estado", String.class)));
    }

    /** Los demas tokens de la persona dejan de ser canal: solo hay un dispositivo activo. */
    public int darDeBajaLosDemas(DSLContext dsl, UUID usuarioId, String tokenVigente) {
        return dsl.update(CANAL)
                .set(DSL.field("estado", String.class), "DADO_DE_BAJA")
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("tipo", String.class).eq(PUSH))
                .and(DSL.field("identificador", String.class).ne(tokenVigente))
                .and(DSL.field("estado", String.class).in("ACTIVO", "NO_ALCANZABLE"))
                .execute();
    }

    public void reactivar(DSLContext dsl, UUID id, String plataforma, OffsetDateTime ahora) {
        dsl.update(CANAL)
                .set(DSL.field("estado", String.class), "ACTIVO")
                .set(DSL.field("rebotes_consecutivos", Short.class), (short) 0)
                .set(DSL.field("verificado", Boolean.class), true)
                .set(DSL.field("verificado_en", OffsetDateTime.class), ahora)
                .set(DSL.field("plataforma", String.class), plataforma)
                .where(DSL.field("id", UUID.class).eq(id))
                .execute();
    }

    public UUID crear(DSLContext dsl, UUID usuarioId, String token, String plataforma, OffsetDateTime ahora) {
        UUID id = UUID.randomUUID();
        dsl.insertInto(CANAL)
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("tipo", String.class), PUSH)
                .set(DSL.field("identificador", String.class), token)
                .set(DSL.field("verificado", Boolean.class), true)
                .set(DSL.field("verificado_en", OffsetDateTime.class), ahora)
                .set(DSL.field("rebotes_consecutivos", Short.class), (short) 0)
                .set(DSL.field("estado", String.class), "ACTIVO")
                .set(DSL.field("plataforma", String.class), plataforma)
                .execute();
        return id;
    }

    /** Baja de todos los canales push vivos de la persona (cierre de sesion). Cuantos quedaron dados de baja. */
    public int darDeBajaTodos(DSLContext dsl, UUID usuarioId) {
        return dsl.update(CANAL)
                .set(DSL.field("estado", String.class), "DADO_DE_BAJA")
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("tipo", String.class).eq(PUSH))
                .and(DSL.field("estado", String.class).in("ACTIVO", "NO_ALCANZABLE"))
                .execute();
    }
}
