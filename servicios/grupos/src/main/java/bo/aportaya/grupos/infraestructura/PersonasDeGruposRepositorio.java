package bo.aportaya.grupos.infraestructura;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** ADR-098 · cuantas personas (o grupos) distintas hay detras de cada indicador comercial con minimo. */
@Repository
public class PersonasDeGruposRepositorio {

    /** Aca se cuentan grupos: los dias que tardo en llenarse uno son de ese grupo, no de una persona. */
    public PersonasDetras gruposConformados(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT c.grupo_id
                          FROM (SELECT grupo_id, min(fecha_hora) AS creado,
                                       min(fecha_hora) FILTER (WHERE estado_nuevo = 'CONFORMADO') AS conformado
                                  FROM grupos.historial_estado_grupo GROUP BY grupo_id) c
                         WHERE c.conformado IS NOT NULL AND c.creado < c.conformado
                           AND (c.conformado AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta));
    }

    /** Las que volvieron a otro grupo dentro de los 60 dias, y como tope las que estaban en uno que finalizo en el periodo. */
    public PersonasDetras deLaRetencion(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        PersonasDetras estaban = PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT p.usuario_id
                          FROM (SELECT grupo_id, min(fecha_hora) AS fin FROM grupos.historial_estado_grupo
                                 WHERE estado_nuevo = 'FINALIZADO' GROUP BY grupo_id) f
                          JOIN grupos.participante p ON p.grupo_id = f.grupo_id
                         WHERE (f.fin AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta));
        PersonasDetras volvieron = PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT p.usuario_id
                          FROM (SELECT grupo_id, min(fecha_hora) AS fin FROM grupos.historial_estado_grupo
                                 WHERE estado_nuevo = 'FINALIZADO' GROUP BY grupo_id) f
                          JOIN grupos.participante p ON p.grupo_id = f.grupo_id
                          JOIN grupos.participante p2 ON p2.usuario_id = p.usuario_id AND p2.grupo_id <> p.grupo_id
                           AND p2.fecha_ingreso >= f.fin AND p2.fecha_ingreso < f.fin + interval '60 days'
                         WHERE (f.fin AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta));
        return PersonasDetras.deTasa(volvieron, estaban);
    }

    /**
     * Un saldo: las que tienen cupo en un grupo que arranco en el periodo, y para el margen tambien todas las que tienen uno. Quien
     * toma el cupo de otro en un grupo que ya andaba no agrega nada al total, asi que no cuenta. El primer dia tampoco: el valor
     * anterior es una foto tomada esa madrugada, y pudo incluir lo que arranco en las primeras horas.
     */
    public PersonasDetras delVolumenComprometido(DSLContext dsl, LocalDate desde, LocalDate hasta, String moneda) {
        return PersonasDetras.deUnSaldo(
                comprometen(dsl, desde, hasta, moneda), comprometen(dsl, LocalDate.EPOCH, hasta, moneda));
    }

    /**
     * Los mismos grupos que suma {@link IndicadoresComercialesRepositorio#volumenComprometido}, o el conteo hablaria de otra gente.
     * Arrancan al pasar a {@code CONFORMADO} (CU-69), en la transaccion que abre el periodo 1. En uno viejo, que se conformaba al
     * completarse las firmas, esa fecha es anterior: cuenta menos personas que entraron, y oculta de mas.
     *
     * <p>Con {@code despuesDe} en el origen entran todas, tambien las de un grupo sin historial.
     */
    private static PersonasDetras comprometen(DSLContext dsl, LocalDate despuesDe, LocalDate hasta, String moneda) {
        return PersonasDetras.deImportes(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT p.usuario_id, g.monto_aporte * (SELECT count(*) FROM grupos.cupo c WHERE c.participante_id = p.id)
                                             * (SELECT count(*) FROM grupos.periodo pe WHERE pe.grupo_id = g.id
                                                   AND pe.estado NOT IN ('LIQUIDADO', 'CERRADO', 'CANCELADO'))
                          FROM grupos.participante p JOIN grupos.grupo g ON g.id = p.grupo_id
                          JOIN LATERAL (SELECT COALESCE(min(h.fecha_hora), 'epoch'::timestamptz + interval '2 days') AS cuando
                                          FROM grupos.historial_estado_grupo h
                                         WHERE h.grupo_id = g.id AND h.estado_nuevo IN ('CONFORMADO', 'EN_CURSO', 'ACTIVO')) a ON true
                         WHERE %s AND g.moneda = ? AND p.estado IN ('ACTIVO', 'EN_MORA')
                           AND (a.cuando AT TIME ZONE 'America/La_Paz')::date > ?
                           AND (a.cuando AT TIME ZONE 'America/La_Paz')::date <= ?
                        """
                                .formatted(GrupoEnMarcha.EN_CURSO),
                        moneda,
                        despuesDe,
                        hasta));
    }
}
