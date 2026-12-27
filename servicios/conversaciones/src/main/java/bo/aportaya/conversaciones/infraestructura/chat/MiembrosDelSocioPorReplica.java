package bo.aportaya.conversaciones.infraestructura.chat;

import static bo.aportaya.conversaciones.generado.Tables.MIEMBRO_SOCIO_CHAT;

import bo.aportaya.conversaciones.dominio.RolDeSocio;
import bo.aportaya.conversaciones.dominio.puertos.MiembrosDelSocio;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@link MiembrosDelSocio} sobre la replica {@code miembro_socio_chat} (ADR-070 §2): nunca se lee la base de
 * publicidad (regla 98.1.1). La alimenta {@link ConsumidorDeMiembrosKafka}.
 *
 * <p>La lectura corre con el rol de sistema dentro de la transaccion en curso (o una propia): la tabla tiene
 * {@code usuario_id} y su politica de fila deniega por omision lo que no es del titular (L1-A8).
 */
@Component
public class MiembrosDelSocioPorReplica implements MiembrosDelSocio {

    private final DSLContext dsl;
    private final TransactionTemplate transaccion;

    public MiembrosDelSocioPorReplica(DSLContext dsl, PlatformTransactionManager transacciones) {
        this.dsl = dsl;
        this.transaccion = new TransactionTemplate(transacciones);
    }

    @Override
    public Optional<RolDeSocio> rolActivo(UUID socioId, UUID usuarioId) {
        return leer(() -> dsl.select(MIEMBRO_SOCIO_CHAT.ROL)
                .from(MIEMBRO_SOCIO_CHAT)
                .where(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID.eq(socioId))
                .and(MIEMBRO_SOCIO_CHAT.USUARIO_ID.eq(usuarioId))
                .and(MIEMBRO_SOCIO_CHAT.ACTIVO.isTrue())
                .fetchOptional(MIEMBRO_SOCIO_CHAT.ROL)
                .map(RolDeSocio::valueOf));
    }

    @Override
    public List<UUID> sociosQueAtiende(UUID usuarioId) {
        return leer(() -> dsl.select(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID)
                .from(MIEMBRO_SOCIO_CHAT)
                .where(MIEMBRO_SOCIO_CHAT.USUARIO_ID.eq(usuarioId))
                .and(MIEMBRO_SOCIO_CHAT.ACTIVO.isTrue())
                .and(MIEMBRO_SOCIO_CHAT.ROL.in(RolDeSocio.ADMIN.name(), RolDeSocio.ATENCION.name()))
                .orderBy(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID)
                .fetch(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID));
    }

    /** Quienes atienden los chats del socio (ADMIN o ATENCION, activos), para el aviso push. Maximo {@code tope}. */
    public List<UUID> atendedores(UUID socioId, int tope) {
        return leer(() -> dsl.select(MIEMBRO_SOCIO_CHAT.USUARIO_ID)
                .from(MIEMBRO_SOCIO_CHAT)
                .where(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID.eq(socioId))
                .and(MIEMBRO_SOCIO_CHAT.ACTIVO.isTrue())
                .and(MIEMBRO_SOCIO_CHAT.ROL.in(RolDeSocio.ADMIN.name(), RolDeSocio.ATENCION.name()))
                .orderBy(MIEMBRO_SOCIO_CHAT.USUARIO_ID)
                .limit(tope)
                .fetch(MIEMBRO_SOCIO_CHAT.USUARIO_ID));
    }

    /**
     * Aplica un cambio de miembro que llega de publicidad. Solo pisa la fila si la version de origen es MAYOR: un evento
     * viejo que llega tarde no deshace uno nuevo (at-least-once, desorden). Si la fila quedo sin verificar, solo la pisa
     * esa version o una posterior.
     *
     * @return si cambio algo
     */
    public boolean aplicar(
            UUID socioId, UUID usuarioId, RolDeSocio rol, boolean activo, long versionOrigen, OffsetDateTime ahora) {
        return leer(() -> {
            boolean cambio = dsl.insertInto(MIEMBRO_SOCIO_CHAT)
                            .set(MIEMBRO_SOCIO_CHAT.ID, UUID.randomUUID())
                            .set(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID, socioId)
                            .set(MIEMBRO_SOCIO_CHAT.USUARIO_ID, usuarioId)
                            .set(MIEMBRO_SOCIO_CHAT.ROL, rol.name())
                            .set(MIEMBRO_SOCIO_CHAT.ACTIVO, activo)
                            .set(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN, versionOrigen)
                            .set(MIEMBRO_SOCIO_CHAT.ACTUALIZADO_EN, ahora)
                            .onConflict(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID, MIEMBRO_SOCIO_CHAT.USUARIO_ID)
                            .doUpdate()
                            .set(MIEMBRO_SOCIO_CHAT.ROL, rol.name())
                            .set(MIEMBRO_SOCIO_CHAT.ACTIVO, activo)
                            .set(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN, versionOrigen)
                            .set(MIEMBRO_SOCIO_CHAT.ACTUALIZADO_EN, ahora)
                            .setNull(MIEMBRO_SOCIO_CHAT.VERSION_SIN_APLICAR)
                            // Con una version sin aplicar no abre nada anterior a ella, y ella misma si se puede
                            // reprocesar. Nunca hacia atras de la ya aplicada: la pudo avanzar una replica de la
                            // version
                            // anterior, que no conoce la marca.
                            .where(MIEMBRO_SOCIO_CHAT
                                    .VERSION_SIN_APLICAR
                                    .isNull()
                                    .and(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN.lt(versionOrigen))
                                    .or(MIEMBRO_SOCIO_CHAT
                                            .VERSION_SIN_APLICAR
                                            .le(versionOrigen)
                                            .and(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN.le(versionOrigen))))
                            .execute()
                    == 1;
            limpiarMarcaSuperada(socioId, usuarioId);
            return cambio;
        });
    }

    /** Ya se aplico algo posterior a lo que habia quedado pendiente: no queda nada por verificar. */
    private void limpiarMarcaSuperada(UUID socioId, UUID usuarioId) {
        dsl.update(MIEMBRO_SOCIO_CHAT)
                .setNull(MIEMBRO_SOCIO_CHAT.VERSION_SIN_APLICAR)
                .where(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID.eq(socioId))
                .and(MIEMBRO_SOCIO_CHAT.USUARIO_ID.eq(usuarioId))
                .and(MIEMBRO_SOCIO_CHAT.VERSION_SIN_APLICAR.lt(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN))
                .execute();
    }

    /**
     * Niega el acceso y anota la version que no se pudo aplicar, haya o no fila. No avanza la version aplicada: el reproceso
     * la corrige. No toca una fila que ya tiene esa version o una posterior.
     *
     * @return si quedo negado por esto
     */
    public boolean sinVerificar(UUID socioId, UUID usuarioId, long versionOrigen, OffsetDateTime ahora) {
        var pendiente = DSL.greatest(
                DSL.coalesce(MIEMBRO_SOCIO_CHAT.VERSION_SIN_APLICAR, versionOrigen), DSL.val(versionOrigen));
        return leer(() -> dsl.update(MIEMBRO_SOCIO_CHAT)
                                .set(MIEMBRO_SOCIO_CHAT.ACTIVO, false)
                                .set(MIEMBRO_SOCIO_CHAT.VERSION_SIN_APLICAR, pendiente)
                                .where(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID.eq(socioId))
                                .and(MIEMBRO_SOCIO_CHAT.USUARIO_ID.eq(usuarioId))
                                .and(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN.lt(versionOrigen))
                                .execute()
                        == 1
                || dsl.insertInto(MIEMBRO_SOCIO_CHAT)
                                .set(MIEMBRO_SOCIO_CHAT.ID, UUID.randomUUID())
                                .set(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID, socioId)
                                .set(MIEMBRO_SOCIO_CHAT.USUARIO_ID, usuarioId)
                                // Sin fila previa: la negada nace con el rol que menos puede.
                                .set(MIEMBRO_SOCIO_CHAT.ROL, RolDeSocio.VENTAS.name())
                                .set(MIEMBRO_SOCIO_CHAT.ACTIVO, false)
                                .set(MIEMBRO_SOCIO_CHAT.VERSION_ORIGEN, 0L)
                                .set(MIEMBRO_SOCIO_CHAT.VERSION_SIN_APLICAR, versionOrigen)
                                .set(MIEMBRO_SOCIO_CHAT.ACTUALIZADO_EN, ahora)
                                .onConflict(MIEMBRO_SOCIO_CHAT.SOCIO_COMERCIAL_ID, MIEMBRO_SOCIO_CHAT.USUARIO_ID)
                                .doNothing()
                                .execute()
                        == 1);
    }

    private <T> T leer(java.util.function.Supplier<T> consulta) {
        return transaccion.execute(t -> Datos.comoSistema(dsl, consulta));
    }
}
