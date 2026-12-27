package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.CUPO;
import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;
import static bo.aportaya.grupos.generado.Tables.SOLICITUD_RETIRO;

import bo.aportaya.grupos.dominio.RetiroPedido;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Solicitudes de retiro, salida del participante y liberacion del cupo. */
@Component
public class RetiroRepositorio {

    /** Toma su fila y dice si sigue activo, leido con la fila ya tomada. */
    public boolean tomarSiSigueActivo(DSLContext dsl, UUID participanteId) {
        return dsl.fetchOptional("SELECT estado FROM grupos.participante WHERE id = ? FOR UPDATE", participanteId)
                .map(f -> "ACTIVO".equals(f.get(0, String.class)))
                .orElse(false);
    }

    public Optional<String> estadoDelParticipante(DSLContext dsl, UUID participanteId) {
        return dsl.select(PARTICIPANTE.ESTADO)
                .from(PARTICIPANTE)
                .where(PARTICIPANTE.ID.eq(participanteId))
                .fetchOptional(PARTICIPANTE.ESTADO);
    }

    public UUID solicitar(
            DSLContext dsl,
            UUID participanteId,
            String motivo,
            String posicion,
            boolean requiereReemplazo,
            java.math.BigDecimal liquidacionCalculada,
            java.math.BigDecimal deudaAlIrse,
            boolean yaHabiaCobrado,
            Optional<UUID> clave,
            OffsetDateTime ahora) {
        return dsl.insertInto(SOLICITUD_RETIRO)
                .set(SOLICITUD_RETIRO.PARTICIPANTE_ID, participanteId)
                .set(SOLICITUD_RETIRO.MOTIVO, motivo)
                .set(SOLICITUD_RETIRO.SOLICITADO_EN, ahora)
                .set(SOLICITUD_RETIRO.ESTADO, "PENDIENTE")
                .set(SOLICITUD_RETIRO.POSICION, posicion)
                .set(SOLICITUD_RETIRO.REQUIERE_REEMPLAZO, requiereReemplazo)
                // Es el MONTO liquidado, no una bandera: el nombre enganya y el tipo no.
                .set(SOLICITUD_RETIRO.LIQUIDACION_CALCULADA, liquidacionCalculada)
                .set(SOLICITUD_RETIRO.DEUDA_AL_IRSE, deudaAlIrse)
                .set(SOLICITUD_RETIRO.YA_HABIA_COBRADO, yaHabiaCobrado)
                .set(
                        SOLICITUD_RETIRO.CLAVE_IDEMPOTENCIA,
                        clave.map(UUID::toString).orElse(null))
                .returning(SOLICITUD_RETIRO.ID)
                .fetchOne(SOLICITUD_RETIRO.ID);
    }

    /** El retiro que esa persona ya habia pedido en ese grupo con esa clave: el reintento recibe el mismo. */
    public Optional<RetiroPedido> pedidoCon(DSLContext dsl, UUID grupoId, UUID usuarioId, UUID clave) {
        return dsl.fetchOptional(
                        """
                        SELECT s.id, s.posicion FROM grupos.solicitud_retiro s
                          JOIN grupos.participante p ON p.id = s.participante_id
                         WHERE p.grupo_id = ? AND p.usuario_id = ? AND s.clave_idempotencia = ?
                        """,
                        grupoId,
                        usuarioId,
                        clave.toString())
                .map(f -> new RetiroPedido(f.get("id", UUID.class), f.get("posicion", String.class)));
    }

    /** Pasa la solicitud a APROBADA solo si sigue PENDIENTE: la precondicion va en la escritura. */
    public boolean marcarLiquidada(DSLContext dsl, UUID solicitudId) {
        return dsl.update(SOLICITUD_RETIRO)
                        .set(SOLICITUD_RETIRO.ESTADO, "APROBADA")
                        .where(SOLICITUD_RETIRO.ID.eq(solicitudId))
                        .and(SOLICITUD_RETIRO.ESTADO.eq("PENDIENTE"))
                        .execute()
                == 1;
    }

    public UUID grupoDe(DSLContext dsl, UUID participanteId) {
        return dsl.select(PARTICIPANTE.GRUPO_ID)
                .from(PARTICIPANTE)
                .where(PARTICIPANTE.ID.eq(participanteId))
                .fetchOne(PARTICIPANTE.GRUPO_ID);
    }

    /** Un retiro que espera el cierre del ciclo de su grupo. */
    public record RetiroPendiente(
            UUID solicitudId, UUID participanteId, UUID grupoId, java.math.BigDecimal monto, String moneda) {}

    /**
     * Los retiros ACREEDORES que esperan, de grupos cuyo ciclo cerro: el grupo esta en un estado terminal, o tiene
     * periodos y todos estan liquidados, cerrados o cancelados. Quien termino cobrando su turno no: se le devolveria lo que ya
     * recibio.
     */
    public java.util.List<RetiroPendiente> pendientesDeGruposCerrados(DSLContext dsl, int limite) {
        return dsl.fetch(
                        """
                        SELECT s.id AS solicitud_id, s.participante_id, g.id AS grupo_id,
                               s.liquidacion_calculada AS monto, g.moneda
                          FROM grupos.solicitud_retiro s
                          JOIN grupos.participante p ON p.id = s.participante_id
                          JOIN grupos.grupo g ON g.id = p.grupo_id
                         WHERE s.estado = 'PENDIENTE'
                           AND s.posicion = 'ACREEDORA'
                           AND NOT %s
                           AND (g.estado IN ('FINALIZADO', 'DISUELTO_ANTICIPADAMENTE', 'CANCELADO')
                                OR (EXISTS (SELECT 1 FROM grupos.periodo pe WHERE pe.grupo_id = g.id)
                                    AND NOT EXISTS (SELECT 1 FROM grupos.periodo pe
                                                     WHERE pe.grupo_id = g.id
                                                       AND pe.estado NOT IN ('LIQUIDADO', 'CERRADO', 'CANCELADO'))))
                         ORDER BY s.solicitado_en, s.id
                         LIMIT ?
                         FOR UPDATE OF s SKIP LOCKED
                        """
                                .formatted(TurnoRepositorio.YA_COBRO),
                        TurnoRepositorio.MARCA_DE_COBRO,
                        limite)
                .map(r -> new RetiroPendiente(
                        r.get("solicitud_id", UUID.class),
                        r.get("participante_id", UUID.class),
                        r.get("grupo_id", UUID.class),
                        r.get("monto", java.math.BigDecimal.class),
                        r.get("moneda", String.class)));
    }

    public boolean esSuParticipante(DSLContext dsl, UUID participanteId, UUID usuarioId) {
        return dsl.fetchExists(
                PARTICIPANTE, PARTICIPANTE.ID.eq(participanteId).and(PARTICIPANTE.USUARIO_ID.eq(usuarioId)));
    }

    /**
     * El participante sale, y su cupo queda libre para quien venga. Falso si no habia un participante ACTIVO que sacar:
     * la precondicion va en la escritura, y dos pedidos a la vez no liquidan dos veces.
     */
    public boolean retirar(DSLContext dsl, UUID participanteId, String motivo, OffsetDateTime ahora) {
        int salieron = dsl.update(PARTICIPANTE)
                .set(PARTICIPANTE.ESTADO, "RETIRADO")
                .set(PARTICIPANTE.FECHA_SALIDA, ahora)
                .set(PARTICIPANTE.MOTIVO_SALIDA, motivo)
                .where(PARTICIPANTE.ID.eq(participanteId))
                .and(PARTICIPANTE.ESTADO.eq("ACTIVO"))
                .execute();
        if (salieron != 1) {
            return false;
        }

        dsl.update(CUPO)
                .set(CUPO.ESTADO, "LIBRE")
                .set(CUPO.PARTICIPANTE_ID, (UUID) null)
                .set(CUPO.LIBERADO_EN, ahora)
                .where(CUPO.PARTICIPANTE_ID.eq(participanteId))
                .execute();
        return true;
    }

    /**
     * Lo que {@code grupos} sabe del ciclo y nadie mas: si ya arranco, si el turno de esta persona se esta entregando ahora, y
     * las cuotas de los periodos que todavia no abrieron ({@code aportes} solo conoce las de los que abrieron).
     * {@code cuotasSinConfirmar}: hay un periodo abierto cuyas cuotas {@code aportes} no habia confirmado cuando se le pregunto
     * cuanto debe; esas no estan ni en su respuesta ni en {@code porAbrir}.
     */
    public record Ciclo(
            boolean arranco,
            boolean suTurnoEstaEnCurso,
            boolean yaCobro,
            boolean cuotasSinConfirmar,
            java.math.BigDecimal porAbrir,
            String moneda) {}

    public Optional<java.time.LocalDate> ultimaEntregaPrevista(DSLContext dsl, UUID participanteId) {
        return Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT max(pe.fecha_entrega_prevista) AS desde FROM grupos.periodo pe
                         WHERE pe.grupo_id = (SELECT p.grupo_id FROM grupos.participante p WHERE p.id = ?)
                        """,
                        participanteId)
                .get("desde", java.time.LocalDate.class));
    }

    /** Toma los turnos de esta persona: el aviso de que cobro espera, y {@link #cicloDe} lee lo que de verdad paso. */
    public void tomarSusTurnos(DSLContext dsl, UUID participanteId) {
        dsl.fetch(
                """
                SELECT t.id FROM grupos.turno t JOIN grupos.cupo c ON c.id = t.cupo_id
                 WHERE c.participante_id = ? ORDER BY t.id FOR UPDATE OF t
                """,
                participanteId);
    }

    /**
     * «Arranco» sale de los periodos y no solo del estado: iniciar deja al grupo {@code CONFORMADO} con el periodo 1 abierto, y
     * leer solo {@code EN_CURSO} hacia pasar por no arrancado a un grupo a mitad de ciclo.
     */
    public Ciclo cicloDe(DSLContext dsl, UUID participanteId, OffsetDateTime aportesLeidosEn) {
        var f = dsl.fetchOne(
                """
                SELECT g.moneda,
                       g.estado IN ('ACTIVO', 'EN_CURSO')
                         OR EXISTS (SELECT 1 FROM grupos.periodo pe WHERE pe.grupo_id = g.id
                                       AND pe.estado NOT IN ('PROGRAMADO', 'CANCELADO')) AS arranco,
                       EXISTS (SELECT 1 FROM grupos.turno t
                                 JOIN grupos.cupo c ON c.id = t.cupo_id
                                 JOIN grupos.periodo pe ON pe.id = t.periodo_id
                                WHERE c.participante_id = p.id AND t.estado <> 'COBRADO'
                                  AND pe.estado IN ('ABIERTO', 'EN_GRACIA')) AS su_turno,
                       EXISTS (SELECT 1 FROM grupos.turno t
                                 JOIN grupos.cupo c ON c.id = t.cupo_id
                                WHERE c.participante_id = p.id AND t.estado = 'COBRADO') AS ya_cobro,
                       EXISTS (SELECT 1 FROM grupos.periodo pe
                                WHERE pe.grupo_id = g.id AND pe.estado IN ('ABIERTO', 'EN_GRACIA')
                                  AND (pe.cuotas_confirmadas IS NULL
                                       OR pe.cuotas_confirmadas_en > ?::timestamptz)) AS sin_confirmar,
                       g.monto_aporte
                         * (SELECT count(*) FROM grupos.periodo pe WHERE pe.grupo_id = g.id AND pe.estado = 'PROGRAMADO')
                         * (SELECT count(*) FROM grupos.cupo c WHERE c.participante_id = p.id) AS por_abrir
                  FROM grupos.grupo g
                  JOIN grupos.participante p ON p.grupo_id = g.id
                 WHERE p.id = ?
                """,
                aportesLeidosEn,
                participanteId);
        return new Ciclo(
                f.get("arranco", Boolean.class),
                f.get("su_turno", Boolean.class),
                f.get("ya_cobro", Boolean.class),
                f.get("sin_confirmar", Boolean.class),
                f.get("por_abrir", java.math.BigDecimal.class),
                f.get("moneda", String.class));
    }
}
