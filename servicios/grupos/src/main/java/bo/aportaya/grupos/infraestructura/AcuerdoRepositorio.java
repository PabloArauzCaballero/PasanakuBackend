package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.ACUERDO;
import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;
import static bo.aportaya.grupos.generado.Tables.VOTO_PARTICIPANTE;
import static org.jooq.impl.DSL.exists;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;

import bo.aportaya.grupos.dominio.ComputoDeVotacion.Sentido;
import bo.aportaya.grupos.dominio.ComputoDeVotacion.VotoPonderado;
import bo.aportaya.grupos.dominio.ResumenDeAcuerdo;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** Acuerdos, votos y el peso de cada participante. */
@Component
public class AcuerdoRepositorio {

    public static final String CANCELADO = "CANCELADO";

    public boolean hayAcuerdoAbierto(DSLContext dsl, UUID grupoId, String tipo, Optional<UUID> afectado) {
        var condicion = ACUERDO.GRUPO_ID.eq(grupoId).and(ACUERDO.TIPO.eq(tipo)).and(ACUERDO.ESTADO.eq("ABIERTO"));
        if (afectado.isPresent()) {
            condicion = condicion.and(ACUERDO.REFERENCIA_AFECTADA_ID.eq(afectado.get()));
        }
        return dsl.fetchExists(dsl.selectFrom(ACUERDO).where(condicion));
    }

    /** Vacio si otra propuesta sobre lo mismo entro a la vez ({@code uq_acuerdo_abierto}, R-GRP-09): espera a la otra y no lanza. */
    public Optional<UUID> proponer(
            DSLContext dsl,
            UUID grupoId,
            String tipo,
            String descripcion,
            UUID propuestoPor,
            BigDecimal quorum,
            Optional<UUID> afectado,
            Optional<UUID> entrante,
            OffsetDateTime abiertoEn,
            OffsetDateTime cierraEn) {
        return Optional.ofNullable(dsl.insertInto(ACUERDO)
                .set(ACUERDO.GRUPO_ID, grupoId)
                .set(ACUERDO.TIPO, tipo)
                .set(ACUERDO.DESCRIPCION, descripcion)
                .set(ACUERDO.PROPUESTO_POR, propuestoPor)
                .set(ACUERDO.QUORUM_REQUERIDO, quorum)
                .set(ACUERDO.VOTOS_A_FAVOR, (short) 0)
                .set(ACUERDO.VOTOS_EN_CONTRA, (short) 0)
                .set(ACUERDO.ABSTENCIONES, (short) 0)
                .set(ACUERDO.ESTADO, "ABIERTO")
                .set(ACUERDO.REFERENCIA_AFECTADA_ID, afectado.orElse(null))
                .set(ACUERDO.ENTRANTE_PARTICIPANTE_ID, entrante.orElse(null))
                .set(ACUERDO.ABIERTO_EN, abiertoEn)
                .set(ACUERDO.CIERRA_EN, cierraEn)
                .onConflictDoNothing()
                .returning(ACUERDO.ID)
                .fetchOne(ACUERDO.ID));
    }

    /**
     * Toma la fila del acuerdo hasta el fin de la transaccion. Votar y cancelar la piden ANTES de mirar nada: sin esto,
     * un voto que todavia no se confirmo no lo ve quien cancela, y se pierde (condicion 195).
     */
    public void tomar(DSLContext dsl, UUID acuerdoId) {
        dsl.select(ACUERDO.ID)
                .from(ACUERDO)
                .where(ACUERDO.ID.eq(acuerdoId))
                .forUpdate()
                .fetch();
    }

    public boolean tieneVotos(DSLContext dsl, UUID acuerdoId) {
        return dsl.fetchExists(dsl.selectFrom(VOTO_PARTICIPANTE).where(VOTO_PARTICIPANTE.ACUERDO_ID.eq(acuerdoId)));
    }

    public Optional<Acuerdo> porId(DSLContext dsl, UUID acuerdoId) {
        Record fila = dsl.select(
                        ACUERDO.GRUPO_ID,
                        ACUERDO.TIPO,
                        ACUERDO.ESTADO,
                        ACUERDO.QUORUM_REQUERIDO,
                        ACUERDO.REFERENCIA_AFECTADA_ID,
                        ACUERDO.ENTRANTE_PARTICIPANTE_ID,
                        ACUERDO.CIERRA_EN)
                .from(ACUERDO)
                .where(ACUERDO.ID.eq(acuerdoId))
                .fetchOne();
        return fila == null
                ? Optional.empty()
                : Optional.of(new Acuerdo(
                        fila.get(ACUERDO.GRUPO_ID),
                        fila.get(ACUERDO.TIPO),
                        fila.get(ACUERDO.ESTADO),
                        fila.get(ACUERDO.QUORUM_REQUERIDO),
                        Optional.ofNullable(fila.get(ACUERDO.REFERENCIA_AFECTADA_ID)),
                        Optional.ofNullable(fila.get(ACUERDO.ENTRANTE_PARTICIPANTE_ID)),
                        fila.get(ACUERDO.CIERRA_EN)));
    }

    /**
     * El peso del participante es la suma de las fracciones de sus cupos. La
     * ponderacion se guarda en el voto y no se recalcula despues.
     */
    public BigDecimal pesoDe(DSLContext dsl, UUID participanteId) {
        BigDecimal peso = dsl.select(org.jooq.impl.DSL.sum(CUPO.FRACCION))
                .from(CUPO)
                .where(CUPO.PARTICIPANTE_ID.eq(participanteId))
                .and(CUPO.ESTADO.eq("OCUPADO"))
                .fetchOne(0, BigDecimal.class);
        return peso == null ? BigDecimal.ZERO : peso;
    }

    public BigDecimal pesoTotalDelGrupo(DSLContext dsl, UUID grupoId) {
        BigDecimal peso = dsl.select(org.jooq.impl.DSL.sum(CUPO.FRACCION))
                .from(CUPO)
                .where(CUPO.GRUPO_ID.eq(grupoId))
                .and(CUPO.ESTADO.eq("OCUPADO"))
                .fetchOne(0, BigDecimal.class);
        return peso == null ? BigDecimal.ZERO : peso;
    }

    /** La unicidad {@code (acuerdo, participante)} es lo que impide votar dos veces. */
    public void votar(
            DSLContext dsl,
            UUID acuerdoId,
            UUID participanteId,
            String sentido,
            BigDecimal peso,
            OffsetDateTime ahora) {
        dsl.insertInto(VOTO_PARTICIPANTE)
                .set(VOTO_PARTICIPANTE.ACUERDO_ID, acuerdoId)
                .set(VOTO_PARTICIPANTE.PARTICIPANTE_ID, participanteId)
                .set(VOTO_PARTICIPANTE.SENTIDO, sentido)
                .set(VOTO_PARTICIPANTE.PESO, peso)
                .set(VOTO_PARTICIPANTE.EMITIDO_EN, ahora)
                .execute();
    }

    public List<VotoPonderado> votosDe(DSLContext dsl, UUID acuerdoId) {
        return dsl.select(VOTO_PARTICIPANTE.SENTIDO, VOTO_PARTICIPANTE.PESO)
                .from(VOTO_PARTICIPANTE)
                .where(VOTO_PARTICIPANTE.ACUERDO_ID.eq(acuerdoId))
                .fetch()
                .map(fila -> new VotoPonderado(
                        Sentido.valueOf(fila.get(VOTO_PARTICIPANTE.SENTIDO)), fila.get(VOTO_PARTICIPANTE.PESO)));
    }

    /**
     * Resuelve el acuerdo solo si sigue {@code ABIERTO}: la precondicion va en la escritura (F1.L3.M07). Con dos
     * votos decisivos a la vez, el segundo {@code UPDATE} espera el candado de la fila, reevalua el {@code WHERE}
     * y no toca nada. Devuelve si esta llamada fue la que resolvio.
     */
    public boolean resolver(
            DSLContext dsl, UUID acuerdoId, String estado, ComputoResumen resumen, OffsetDateTime ahora) {
        return dsl.update(ACUERDO)
                        .set(ACUERDO.ESTADO, estado)
                        .set(ACUERDO.VOTOS_A_FAVOR, resumen.aFavor())
                        .set(ACUERDO.VOTOS_EN_CONTRA, resumen.enContra())
                        .set(ACUERDO.ABSTENCIONES, resumen.abstenciones())
                        .set(ACUERDO.RESUELTO_EN, ahora)
                        .where(ACUERDO.ID.eq(acuerdoId))
                        .and(ACUERDO.ESTADO.eq("ABIERTO"))
                        .execute()
                == 1;
    }

    public boolean loPropuso(DSLContext dsl, UUID acuerdoId, UUID usuarioId) {
        return dsl.fetchExists(
                dsl.selectFrom(ACUERDO).where(ACUERDO.ID.eq(acuerdoId)).and(ACUERDO.PROPUESTO_POR.eq(usuarioId)));
    }

    /** Solo si sigue {@code ABIERTO}: la precondicion va en la escritura. */
    public boolean cancelar(DSLContext dsl, UUID acuerdoId, OffsetDateTime ahora) {
        return dsl.update(ACUERDO)
                        .set(ACUERDO.ESTADO, CANCELADO)
                        .set(ACUERDO.RESUELTO_EN, ahora)
                        .where(ACUERDO.ID.eq(acuerdoId))
                        .and(ACUERDO.ESTADO.eq("ABIERTO"))
                        .execute()
                == 1;
    }

    /** El acuerdo ya produjo su efecto: no vuelve a autorizar nada. */
    public boolean marcarEjecutado(DSLContext dsl, UUID acuerdoId, OffsetDateTime ahora) {
        return dsl.update(ACUERDO)
                        .set(ACUERDO.ESTADO, "EJECUTADO")
                        .set(ACUERDO.EJECUTADO_EN, ahora)
                        .where(ACUERDO.ID.eq(acuerdoId))
                        .and(ACUERDO.ESTADO.eq("APROBADO"))
                        .execute()
                == 1;
    }

    /** Los acuerdos del grupo, filtrados y vistos por {@code usuarioId}; los mas nuevos primero. */
    public List<ResumenDeAcuerdo> delGrupo(
            DSLContext dsl,
            UUID grupoId,
            Optional<String> tipo,
            Optional<String> estado,
            Optional<UUID> afectado,
            UUID usuarioId) {
        var votante = PARTICIPANTE.as("votante");
        var conVotos =
                field(exists(selectOne().from(VOTO_PARTICIPANTE).where(VOTO_PARTICIPANTE.ACUERDO_ID.eq(ACUERDO.ID))));
        var yaVote = field(exists(selectOne()
                .from(VOTO_PARTICIPANTE)
                .join(votante)
                .on(votante.ID.eq(VOTO_PARTICIPANTE.PARTICIPANTE_ID))
                .where(VOTO_PARTICIPANTE.ACUERDO_ID.eq(ACUERDO.ID))
                .and(votante.USUARIO_ID.eq(usuarioId))));
        var condicion = ACUERDO.GRUPO_ID.eq(grupoId);
        if (tipo.isPresent()) condicion = condicion.and(ACUERDO.TIPO.eq(tipo.get()));
        if (estado.isPresent()) condicion = condicion.and(ACUERDO.ESTADO.eq(estado.get()));
        if (afectado.isPresent()) condicion = condicion.and(ACUERDO.REFERENCIA_AFECTADA_ID.eq(afectado.get()));
        return dsl.select(
                        ACUERDO.ID,
                        ACUERDO.TIPO,
                        ACUERDO.ESTADO,
                        ACUERDO.DESCRIPCION,
                        ACUERDO.REFERENCIA_AFECTADA_ID,
                        PARTICIPANTE.USUARIO_ID,
                        ACUERDO.CIERRA_EN,
                        ACUERDO.PROPUESTO_POR,
                        yaVote,
                        conVotos)
                .from(ACUERDO)
                // Quien entra, como usuario: es lo que la app conoce de cada integrante.
                .leftJoin(PARTICIPANTE)
                .on(PARTICIPANTE.ID.eq(ACUERDO.ENTRANTE_PARTICIPANTE_ID))
                .where(condicion)
                .orderBy(ACUERDO.ABIERTO_EN.desc(), ACUERDO.ID)
                .limit(50)
                .fetch(r -> new ResumenDeAcuerdo(
                        r.get(ACUERDO.ID),
                        r.get(ACUERDO.TIPO),
                        r.get(ACUERDO.ESTADO),
                        r.get(ACUERDO.DESCRIPCION),
                        Optional.ofNullable(r.get(ACUERDO.REFERENCIA_AFECTADA_ID)),
                        Optional.ofNullable(r.get(PARTICIPANTE.USUARIO_ID)),
                        r.get(ACUERDO.CIERRA_EN),
                        usuarioId.equals(r.get(ACUERDO.PROPUESTO_POR)),
                        r.get(yaVote),
                        r.get(conVotos)));
    }

    public record Acuerdo(
            UUID grupoId,
            String tipo,
            String estado,
            BigDecimal quorum,
            Optional<UUID> afectado,
            Optional<UUID> entrante,
            OffsetDateTime cierraEn) {}

    public record ComputoResumen(short aFavor, short enContra, short abstenciones) {}
}
