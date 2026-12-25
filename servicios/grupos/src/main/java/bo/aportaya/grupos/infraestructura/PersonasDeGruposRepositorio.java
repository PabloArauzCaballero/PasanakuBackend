package bo.aportaya.grupos.infraestructura;

import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** ADR-098 · cuantas personas (o grupos) distintas hay detras de cada indicador comercial con minimo. */
@Repository
public class PersonasDeGruposRepositorio {

    /** Aca se cuentan grupos: los dias que tardo en llenarse uno son de ese grupo, no de una persona. */
    public PersonasDetras gruposConformados(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        return PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        SELECT (c.conformado AT TIME ZONE 'America/La_Paz')::date, c.grupo_id
                          FROM (SELECT grupo_id, min(fecha_hora) AS creado,
                                       min(fecha_hora) FILTER (WHERE estado_nuevo = 'CONFORMADO') AS conformado
                                  FROM grupos.historial_estado_grupo GROUP BY grupo_id) c
                         WHERE c.conformado IS NOT NULL AND c.creado < c.conformado
                           AND (c.conformado AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        periodo.rango().inicio(),
                        periodo.rango().fin()));
    }

    /** Las que estaban en un grupo que finalizo en el periodo. */
    public PersonasDetras deGruposFinalizados(DSLContext dsl, PeriodoDeTablero periodo, int minimo) {
        return PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        SELECT (f.fin AT TIME ZONE 'America/La_Paz')::date, p.usuario_id
                          FROM (SELECT grupo_id, min(fecha_hora) AS fin FROM grupos.historial_estado_grupo
                                 WHERE estado_nuevo = 'FINALIZADO' GROUP BY grupo_id) f
                          JOIN grupos.participante p ON p.grupo_id = f.grupo_id
                         WHERE (f.fin AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        periodo.rango().inicio(),
                        periodo.rango().fin()));
    }

    /**
     * Un saldo: las que entraron, salieron o estan en un grupo que cambio de estado en el periodo, y como tope las que tienen
     * cupo en un grupo en curso.
     */
    public PersonasDetras delVolumenComprometido(DSLContext dsl, PeriodoDeTablero periodo, String moneda, int minimo) {
        LocalDate desde = periodo.rango().inicio();
        LocalDate hasta = periodo.rango().fin();
        PersonasDetras loMovieron = PersonasDetras.contar(
                dsl,
                periodo,
                minimo,
                DSL.resultQuery(
                        """
                        SELECT (m.cuando AT TIME ZONE 'America/La_Paz')::date, m.usuario_id
                          FROM (SELECT grupo_id, usuario_id, fecha_ingreso AS cuando FROM grupos.participante
                                UNION ALL
                                SELECT grupo_id, usuario_id, fecha_salida FROM grupos.participante
                                UNION ALL
                                SELECT h.grupo_id, p.usuario_id, h.fecha_hora FROM grupos.historial_estado_grupo h
                                  JOIN grupos.participante p ON p.grupo_id = h.grupo_id) m
                          JOIN grupos.grupo g ON g.id = m.grupo_id AND g.moneda = ?
                         WHERE (m.cuando AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        moneda,
                        desde,
                        hasta));
        long tienenCupo = dsl.fetchSingle(
                        """
                        SELECT count(DISTINCT p.usuario_id) FROM grupos.participante p
                          JOIN grupos.grupo g ON g.id = p.grupo_id
                         WHERE g.estado IN ('EN_CURSO', 'ACTIVO') AND g.moneda = ? AND p.estado IN ('ACTIVO', 'EN_MORA')
                        """,
                        moneda)
                .get(0, Long.class);
        return PersonasDetras.deSaldo(loMovieron, tienenCupo);
    }
}
