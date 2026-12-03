package bo.aportaya.grupos.infraestructura;

import java.math.BigDecimal;
import java.time.LocalDate;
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
                       estado, monto_objetivo, monto_recaudado, cupos_morosos)
                    VALUES (?, ?, ?, ?, ?, ?, 'PROGRAMADO', ?, 0, 0)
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

    /**
     * R8-18 · un lote de periodos {@code ABIERTO} de grupos en curso para la reconciliacion de cuotas, en orden de id y desde
     * {@code desde} (keyset: cada lote empieza donde termino el anterior, nunca se carga todo). Se saltean los que tienen un
     * {@code grupos.periodo_abierto} de hace menos de {@code margenSegundos}: a esos todavia los esta atendiendo el listener.
     */
    public List<UUID> abiertosParaReconciliar(DSLContext dsl, UUID desde, int lote, long margenSegundos) {
        return dsl.fetch(
                        """
                        SELECT p.id FROM grupos.periodo p
                         WHERE p.estado = 'ABIERTO' AND p.id > ?
                           AND EXISTS (SELECT 1 FROM grupos.grupo g
                                        WHERE g.id = p.grupo_id AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO'))
                           AND NOT EXISTS (SELECT 1 FROM grupos.evento_dominio e
                                            WHERE e.agregado_id = p.id AND e.tipo = 'grupos.periodo_abierto'
                                              AND e.ocurrido_en > now() - make_interval(secs => ?))
                         ORDER BY p.id
                         LIMIT ?
                        """,
                        desde,
                        margenSegundos,
                        lote)
                .map(f -> f.get(0, UUID.class));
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
