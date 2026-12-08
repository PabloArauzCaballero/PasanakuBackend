package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.ACUERDO;
import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;
import static bo.aportaya.grupos.generado.Tables.TRASPASO_CUPO;
import static bo.aportaya.grupos.generado.Tables.TURNO;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Traspaso del cupo entre participantes. */
@Component
public class TraspasoRepositorio {

    public Optional<EstadoDelCupo> estadoDelCupo(DSLContext dsl, UUID cupoId) {
        Record fila = dsl.select(CUPO.ESTADO, CUPO.PARTICIPANTE_ID, CUPO.GRUPO_ID)
                .from(CUPO)
                .where(CUPO.ID.eq(cupoId))
                .fetchOne();
        if (fila == null) {
            return Optional.empty();
        }
        boolean cobrado = dsl.fetchExists(
                dsl.selectFrom(TURNO).where(TURNO.CUPO_ID.eq(cupoId)).and(TURNO.ESTADO.eq("COBRADO")));
        return Optional.of(new EstadoDelCupo(
                fila.get(CUPO.ESTADO),
                Optional.ofNullable(fila.get(CUPO.PARTICIPANTE_ID)),
                fila.get(CUPO.GRUPO_ID),
                cobrado));
    }

    /** El traspaso que ya aplico ese acuerdo a ese cupo para ese entrante, si existe (reintento). */
    public java.util.Optional<UUID> yaTraspasado(DSLContext dsl, UUID cupoId, UUID acuerdoId, UUID entranteId) {
        return yaTraspasadoPor(dsl, cupoId, acuerdoId, entranteId, java.util.Optional.empty());
    }

    /**
     * Igual que {@link #yaTraspasado}, y si se dice quien llama, solo cuenta el traspaso que ESA persona hizo como
     * saliente: el reintento devuelve el traspaso a quien lo pidio, no a otro participante que conozca el acuerdo.
     */
    public java.util.Optional<UUID> yaTraspasadoPor(
            DSLContext dsl, UUID cupoId, UUID acuerdoId, UUID entranteId, java.util.Optional<UUID> saliente) {
        var fila = dsl.fetchOne(
                """
                SELECT id FROM grupos.traspaso_cupo
                 WHERE cupo_id = ? AND aprobado_por_acuerdo_id = ? AND participante_destino_id = ?
                   AND (?::uuid IS NULL OR participante_origen_id = ?::uuid)
                 ORDER BY fecha DESC LIMIT 1
                """,
                cupoId,
                acuerdoId,
                entranteId,
                saliente.orElse(null),
                saliente.orElse(null));
        return fila == null ? java.util.Optional.empty() : java.util.Optional.of(fila.get("id", UUID.class));
    }

    public UUID registrar(
            DSLContext dsl,
            UUID cupoId,
            UUID origen,
            UUID destino,
            String motivo,
            boolean derechoDeCobro,
            Optional<UUID> acuerdoId,
            OffsetDateTime ahora) {
        return dsl.insertInto(TRASPASO_CUPO)
                .set(TRASPASO_CUPO.CUPO_ID, cupoId)
                .set(TRASPASO_CUPO.PARTICIPANTE_ORIGEN_ID, origen)
                .set(TRASPASO_CUPO.PARTICIPANTE_DESTINO_ID, destino)
                .set(TRASPASO_CUPO.MOTIVO, motivo)
                // Cero, y es una afirmacion: la deuda NO viaja con el cupo. Las
                // obligaciones vencidas se quedan con quien las genero (R-GRP-11).
                // Sin esto, un cupo seria una forma de venderle a alguien la deuda
                // de otro. La columna es numeric —el MONTO traspasado—, y por eso
                // se puede decir «cero» en vez de solo «no».
                .set(TRASPASO_CUPO.DEUDA_TRANSFERIDA, java.math.BigDecimal.ZERO)
                .set(TRASPASO_CUPO.DERECHO_COBRO_TRANSFERIDO, derechoDeCobro)
                .set(TRASPASO_CUPO.APROBADO_POR_ACUERDO_ID, acuerdoId.orElse(null))
                .set(TRASPASO_CUPO.FECHA, ahora)
                .returning(TRASPASO_CUPO.ID)
                .fetchOne(TRASPASO_CUPO.ID);
    }

    /**
     * El cupo cambia de manos; el TURNO no se toca.
     *
     * <p>La posicion en el calendario es del cupo, no de la persona: si se moviera,
     * traspasar seria una forma de adelantar el propio turno.
     *
     * <p>Precondicion en la escritura (regla 96.3.2, R11H9-02): el cupo cambia de manos solo si sigue siendo del
     * saliente. Devuelve {@code false} sin tocar nada mas si no lo es.
     */
    public boolean traspasar(
            DSLContext dsl, UUID cupoId, UUID entrante, UUID saliente, String motivo, OffsetDateTime ahora) {
        int movidos = dsl.update(CUPO)
                .set(CUPO.PARTICIPANTE_ID, entrante)
                .where(CUPO.ID.eq(cupoId))
                .and(CUPO.PARTICIPANTE_ID.eq(saliente))
                .execute();
        if (movidos == 0) {
            return false;
        }

        dsl.update(PARTICIPANTE)
                .set(PARTICIPANTE.ESTADO, "RETIRADO")
                .set(PARTICIPANTE.FECHA_SALIDA, ahora)
                .set(PARTICIPANTE.MOTIVO_SALIDA, motivo)
                .where(PARTICIPANTE.ID.eq(saliente))
                .execute();

        dsl.update(PARTICIPANTE)
                .set(PARTICIPANTE.ESTADO, "ACTIVO")
                .where(PARTICIPANTE.ID.eq(entrante))
                .execute();
        return true;
    }

    /**
     * Si el cupo ya cambio de manos con OTRO traspaso desde que se abrio la votacion de ese acuerdo. El voto fue
     * sobre el titular de ese momento: no autoriza a quitarle el cupo a quien lo recibio despues (CU-66 sin titular
     * que comprobar). Sin acuerdo no hay voto que vencer. Se consulta con el cupo ya bloqueado.
     */
    public boolean traspasadoDesdeQueSeVoto(DSLContext dsl, UUID cupoId, Optional<UUID> acuerdo) {
        if (acuerdo.isEmpty()) {
            return false;
        }
        UUID acuerdoId = acuerdo.get();
        return dsl.fetchExists(dsl.selectOne()
                .from(TRASPASO_CUPO)
                .join(ACUERDO)
                .on(ACUERDO.ID.eq(acuerdoId))
                .where(TRASPASO_CUPO.CUPO_ID.eq(cupoId))
                .and(TRASPASO_CUPO.REVERTIDO_EN.isNull())
                .and(TRASPASO_CUPO.APROBADO_POR_ACUERDO_ID.isDistinctFrom(acuerdoId))
                .and(TRASPASO_CUPO.FECHA.ge(ACUERDO.ABIERTO_EN)));
    }

    /**
     * El cupo, BLOQUEADO para la operacion: dos cesiones del mismo cupo que llegan a la vez se turnan en vez de pisarse.
     * Misma forma que {@link #estadoDelCupo}.
     */
    public Optional<EstadoDelCupo> bloquearCupo(DSLContext dsl, UUID cupoId) {
        Record fila = dsl.select(CUPO.ESTADO, CUPO.PARTICIPANTE_ID, CUPO.GRUPO_ID)
                .from(CUPO)
                .where(CUPO.ID.eq(cupoId))
                .forUpdate()
                .fetchOne();
        if (fila == null) {
            return Optional.empty();
        }
        boolean cobrado = dsl.fetchExists(
                dsl.selectFrom(TURNO).where(TURNO.CUPO_ID.eq(cupoId)).and(TURNO.ESTADO.eq("COBRADO")));
        return Optional.of(new EstadoDelCupo(
                fila.get(CUPO.ESTADO),
                Optional.ofNullable(fila.get(CUPO.PARTICIPANTE_ID)),
                fila.get(CUPO.GRUPO_ID),
                cobrado));
    }

    /** Si ese participante es ACTIVO en ESE grupo: la cesion no entrega un cupo a alguien que no esta dentro. */
    public boolean esParticipanteActivoDe(DSLContext dsl, UUID participanteId, UUID grupoId) {
        return dsl.fetchExists(dsl.selectFrom(PARTICIPANTE)
                .where(PARTICIPANTE.ID.eq(participanteId))
                .and(PARTICIPANTE.GRUPO_ID.eq(grupoId))
                .and(PARTICIPANTE.ESTADO.eq("ACTIVO")));
    }

    /**
     * El titular del cupo cambia por una cesion de derecho del mercado; NADA mas: el turno no se mueve, y los estados de
     * los participantes tampoco (el vendedor puede conservar otros cupos; el comprador ya estaba dentro).
     */
    public void reasignarCupo(DSLContext dsl, UUID cupoId, UUID nuevoTitular) {
        dsl.update(CUPO)
                .set(CUPO.PARTICIPANTE_ID, nuevoTitular)
                .where(CUPO.ID.eq(cupoId))
                .execute();
    }

    public record EstadoDelCupo(String estado, Optional<UUID> participanteId, UUID grupoId, boolean turnoCobrado) {}
}
