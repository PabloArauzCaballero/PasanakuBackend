package bo.aportaya.grupos.infraestructura;

import static bo.aportaya.grupos.generado.Tables.PARTICIPANTE;

import bo.aportaya.grupos.dominio.EstadoDeParticipante;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * El calendario de periodos de un grupo, que se arma cuando se conforma (2026-10-20). Un periodo por cupo: es
 * lo que el sorteo necesita para asignar un turno a cada uno (CU-60, AP-CU60-09).
 *
 * <p>Supuesto registrado (a confirmar con producto): el periodo n empieza en {@code fecha_inicio + (n-1)·paso}
 * —o hoy, si la fecha de inicio ya paso—, vence el ultimo dia de su paso, la gracia son los {@code dias_gracia}
 * del grupo y la entrega se preve para el dia siguiente a la gracia. Idempotente: un periodo que ya existe no se
 * toca.
 */
@Component
public class CalendarioDelGrupoRepositorio {

    public int generar(DSLContext dsl, UUID grupoId, LocalDate hoy) {
        Record g = dsl.fetchOne(
                """
                SELECT fecha_inicio, periodicidad, dias_gracia, num_periodos, cupos_totales, monto_aporte
                  FROM grupos.grupo WHERE id = ?
                """,
                grupoId);
        if (g == null) return 0;
        LocalDate inicio = g.get("fecha_inicio", LocalDate.class);
        if (inicio.isBefore(hoy)) inicio = hoy;
        String periodicidad = g.get("periodicidad", String.class);
        int gracia = g.get("dias_gracia", Integer.class);
        int periodos = g.get("num_periodos", Integer.class);
        BigDecimal objetivo = g.get("monto_aporte", BigDecimal.class)
                .multiply(BigDecimal.valueOf(g.get("cupos_totales", Integer.class)));
        int creados = 0;
        for (int n = 1; n <= periodos; n++) {
            LocalDate desde = sumar(inicio, periodicidad, n - 1);
            LocalDate limite = sumar(inicio, periodicidad, n).minusDays(1);
            LocalDate finGracia = limite.plusDays(gracia);
            creados += dsl.execute(
                    """
                    INSERT INTO grupos.periodo
                      (grupo_id, numero, fecha_inicio, fecha_limite_pago, fecha_fin_gracia, fecha_entrega_prevista,
                       estado, monto_objetivo, cupos_morosos)
                    VALUES (?, ?, ?, ?, ?, ?, 'PROGRAMADO', ?, 0)
                    ON CONFLICT (grupo_id, numero) DO NOTHING
                    """,
                    grupoId,
                    (short) n,
                    desde,
                    limite,
                    finGracia,
                    finGracia.plusDays(1),
                    objetivo);
        }
        return creados;
    }

    /**
     * {@code Periodo.abrir()} del periodo 1 al iniciar el grupo (B-15): la cuota 1 nace al iniciar (R-GRP-20) y CU-21
     * genera las obligaciones «al abrir el periodo», asi que el periodo 1 se abre en el mismo momento, aunque su
     * {@code fecha_inicio} sea futura. La precondicion va en la escritura: solo un periodo 1 {@code PROGRAMADO} pasa a
     * {@code ABIERTO}; otra vez no cambia nada.
     *
     * @return el periodo 1 si este llamado hizo la transicion; vacio si ya estaba abierto (o no existe).
     */
    public Optional<UUID> abrirElPrimero(DSLContext dsl, UUID grupoId) {
        return dsl.fetchOptional(
                        """
                        UPDATE grupos.periodo SET estado = 'ABIERTO'
                         WHERE grupo_id = ? AND numero = 1 AND estado = 'PROGRAMADO'
                        RETURNING id
                        """,
                        grupoId)
                .map(f -> f.get(0, UUID.class));
    }

    /**
     * {@code Periodo.abrir()} de los periodos cuyo dia llego (B-15). Una vuelta abre, por grupo en curso
     * ({@code CONFORMADO}, {@code ACTIVO} o {@code EN_CURSO}), los periodos {@code PROGRAMADO} con
     * {@code fecha_inicio <= hoy} que no tienen un periodo anterior todavia {@code PROGRAMADO}: se abren en orden. Toda la
     * condicion va en el {@code UPDATE} (regla 96.3.2): dos vueltas a la vez no abren dos veces el mismo periodo, porque la
     * segunda ya no lo ve {@code PROGRAMADO}. Un grupo suspendido o terminado no abre nada.
     *
     * @return los periodos que esta vuelta paso a {@code ABIERTO}; vacia si no habia ninguno.
     */
    public List<UUID> abrirLosQueLlegaron(DSLContext dsl, LocalDate hoy) {
        return dsl.fetch(
                        """
                        UPDATE grupos.periodo p SET estado = 'ABIERTO'
                         WHERE p.estado = 'PROGRAMADO' AND p.fecha_inicio <= ?
                           AND EXISTS (SELECT 1 FROM grupos.grupo g
                                        WHERE g.id = p.grupo_id AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO'))
                           AND NOT EXISTS (SELECT 1 FROM grupos.periodo a
                                            WHERE a.grupo_id = p.grupo_id AND a.numero < p.numero
                                              AND a.estado = 'PROGRAMADO')
                        RETURNING p.id
                        """,
                        hoy)
                .map(f -> f.get(0, UUID.class));
    }

    /**
     * Cuantos periodos podria abrir, como mucho, una vuelta con esta fecha: los {@code PROGRAMADO} con la fecha cumplida en
     * grupos en curso. Es el tope de pasadas de {@link #abrirLosQueLlegaron} (R8-03): cada pasada abre al menos uno de
     * estos, asi que mas pasadas que esto significan que el {@code UPDATE} devuelve filas que no saca de {@code PROGRAMADO}.
     */
    public int porAbrir(DSLContext dsl, LocalDate hoy) {
        return dsl.fetchOne(
                        """
                        SELECT count(*)::int FROM grupos.periodo p
                         WHERE p.estado = 'PROGRAMADO' AND p.fecha_inicio <= ?
                           AND EXISTS (SELECT 1 FROM grupos.grupo g
                                        WHERE g.id = p.grupo_id AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO'))
                        """,
                        hoy)
                .get(0, Integer.class);
    }

    /** Un periodo a reconciliar y cuantas cuotas tiene que tener: sus cupos {@code OCUPADO} con titular, hoy. */
    public record PorReconciliar(UUID periodoId, int esperados) {}

    /**
     * R8-18 · un lote de periodos {@code ABIERTO} de grupos en curso para la reconciliacion de cuotas, en orden de id y desde
     * {@code desde} (keyset: cada lote empieza donde termino el anterior, nunca se carga todo). Se saltean los que tienen un
     * {@code grupos.periodo_abierto} de hace menos de {@code margenSegundos}: a esos todavia los esta atendiendo el listener.
     *
     * <p>R8-20: cada uno viene con sus {@code esperados}, los cupos {@code OCUPADO} con titular del grupo: los MISMOS que
     * viajan en {@code periodo_abierto} ({@link CalendarioDeAportesRepositorio#deLosCupos}). R8-21: se saltean tambien los ya
     * confirmados con esa misma cantidad ({@code cuotas_confirmadas = esperados}): solo vuelve a preguntarse por uno sin
     * confirmar o cuyo numero de cupos ocupados cambio desde la confirmacion.
     */
    public List<PorReconciliar> abiertosParaReconciliar(DSLContext dsl, UUID desde, int lote, long margenSegundos) {
        return dsl.fetch(
                        """
                        SELECT p.id, e.esperados FROM grupos.periodo p
                          CROSS JOIN LATERAL (
                                SELECT count(*)::int AS esperados FROM grupos.cupo c
                                 WHERE c.grupo_id = p.grupo_id AND c.estado = 'OCUPADO'
                                   AND c.participante_id IS NOT NULL) e
                         WHERE p.estado = 'ABIERTO' AND p.id > ?
                           AND p.cuotas_confirmadas IS DISTINCT FROM e.esperados
                           AND EXISTS (SELECT 1 FROM grupos.grupo g
                                        WHERE g.id = p.grupo_id AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO'))
                           AND NOT EXISTS (SELECT 1 FROM grupos.evento_dominio ev
                                            WHERE ev.agregado_id = p.id AND ev.tipo = 'grupos.periodo_abierto'
                                              AND ev.ocurrido_en > now() - make_interval(secs => ?))
                         ORDER BY p.id
                         LIMIT ?
                        """,
                        desde,
                        margenSegundos,
                        lote)
                .map(f -> new PorReconciliar(f.get(0, UUID.class), f.get(1, Integer.class)));
    }

    /**
     * R8-21 · la marca de «reconciliado»: `aportes` confirmo {@code esperados} cuotas para este periodo. Solo sobre uno que
     * sigue {@code ABIERTO}. No es un dato de dinero ni de personas: es el recuerdo de la red de seguridad para no volver a
     * preguntar. {@code true} si quedo marcada.
     */
    public boolean confirmarCuotas(DSLContext dsl, UUID periodoId, int esperados, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE grupos.periodo SET cuotas_confirmadas = ?, cuotas_confirmadas_en = ?::timestamptz
                         WHERE id = ? AND estado = 'ABIERTO'
                        """,
                        (short) esperados,
                        ahora,
                        periodoId)
                == 1;
    }

    /**
     * H3.S7.M3 · cierra el ciclo de los grupos cuyo ULTIMO periodo (el de {@code numero = num_periodos}) ya esta
     * {@code CERRADO} o {@code LIQUIDADO} y que no tienen ningun periodo vivo: el grupo pasa a {@code FINALIZADO}. La
     * precondicion va en la escritura (regla 96.3.2): un grupo que ya no esta en curso no se ve, asi que dos vueltas a la
     * vez cierran el ciclo una sola vez. Un grupo {@code SUSPENDIDO}, cancelado o disuelto no cierra ciclo. Cuenta
     * {@code CONFORMADO}: iniciar deja al grupo ahi y nadie lo pasa a {@code EN_CURSO} (los mismos tres de la apertura).
     *
     * @return los grupos cuyo ciclo cerro esta vuelta
     */
    public List<CicloCerrado> cerrarLosCiclosTerminados(DSLContext dsl) {
        // Toma SOLO los que terminaron: tomarlos a todos frenaba a cualquier grupo en curso mientras dura la vuelta. La
        // segunda
        // sentencia vuelve a mirar los periodos con las filas ya tomadas.
        UUID[] terminados = dsl.fetch(
                        """
                        SELECT g.id FROM grupos.grupo g
                         WHERE g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO')
                           AND EXISTS (SELECT 1 FROM grupos.periodo u
                                        WHERE u.grupo_id = g.id AND u.numero = g.num_periodos
                                          AND u.estado IN ('CERRADO', 'LIQUIDADO'))
                           AND NOT EXISTS (SELECT 1 FROM grupos.periodo v
                                            WHERE v.grupo_id = g.id
                                              AND v.estado NOT IN ('CERRADO', 'LIQUIDADO', 'CANCELADO'))
                         ORDER BY g.id FOR UPDATE OF g
                        """)
                .map(f -> f.get(0, UUID.class))
                .toArray(UUID[]::new);
        return dsl.fetch(
                        """
                        UPDATE grupos.grupo g SET estado = 'FINALIZADO'
                          FROM (SELECT id, estado FROM grupos.grupo
                                 WHERE id = ANY (?::uuid[])) antes
                         WHERE g.id = antes.id AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO')
                           AND EXISTS (SELECT 1 FROM grupos.periodo u
                                        WHERE u.grupo_id = g.id AND u.numero = g.num_periodos
                                          AND u.estado IN ('CERRADO', 'LIQUIDADO'))
                           AND NOT EXISTS (SELECT 1 FROM grupos.periodo v
                                            WHERE v.grupo_id = g.id
                                              AND v.estado NOT IN ('CERRADO', 'LIQUIDADO', 'CANCELADO'))
                        RETURNING g.id, antes.estado
                        """,
                        (Object) terminados)
                .map(f -> new CicloCerrado(f.get(0, UUID.class), f.get(1, String.class)));
    }

    /** Un grupo que termino en esta vuelta y desde que estado. */
    public record CicloCerrado(UUID grupoId, String estadoAnterior) {}

    /** El historial del cierre del ciclo; atribuye al creador (la FK exige un usuario real) y el motivo dice que fue el sistema. */
    public void registrarCierreDelCiclo(DSLContext dsl, CicloCerrado cerrado, String motivo, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO grupos.historial_estado_grupo
                    (grupo_id, estado_anterior, estado_nuevo, motivo, ejecutado_por, fecha_hora)
                SELECT ?::uuid, ?::text, 'FINALIZADO', ?::text, a.creador_id, ?::timestamptz
                  FROM grupos.alta_grupo a WHERE a.grupo_id = ?
                """,
                cerrado.grupoId(),
                cerrado.estadoAnterior(),
                motivo,
                ahora,
                cerrado.grupoId());
    }

    /**
     * Los usuarios que siguen en el grupo, cada uno una vez y en orden estable: a quienes se avisa que termino. Los
     * estados salen del dominio; quien se retiro, fue expulsado o fue reemplazado no esta.
     */
    public List<UUID> usuariosVinculados(DSLContext dsl, UUID grupoId) {
        return dsl.selectDistinct(PARTICIPANTE.USUARIO_ID)
                .from(PARTICIPANTE)
                .where(PARTICIPANTE.GRUPO_ID.eq(grupoId))
                .and(PARTICIPANTE.ESTADO.in(
                        EstadoDeParticipante.VINCULADOS.stream().map(Enum::name).toList()))
                .orderBy(PARTICIPANTE.USUARIO_ID)
                .fetch(PARTICIPANTE.USUARIO_ID);
    }

    /** Si el periodo sigue {@code ABIERTO}: se lee con la fila tomada, para que el re-aviso no salga de uno que se cerro. */
    public boolean sigueAbierto(DSLContext dsl, UUID periodoId) {
        return dsl.fetchOptional(
                        "SELECT 1 FROM grupos.periodo WHERE id = ? AND estado = 'ABIERTO' FOR UPDATE", periodoId)
                .isPresent();
    }

    private static LocalDate sumar(LocalDate desde, String periodicidad, int pasos) {
        return switch (periodicidad) {
            case "SEMANAL" -> desde.plusWeeks(pasos);
            case "QUINCENAL" -> desde.plusDays(15L * pasos);
            case "BIMENSUAL" -> desde.plusMonths(2L * pasos);
            default -> desde.plusMonths(pasos);
        };
    }
}
