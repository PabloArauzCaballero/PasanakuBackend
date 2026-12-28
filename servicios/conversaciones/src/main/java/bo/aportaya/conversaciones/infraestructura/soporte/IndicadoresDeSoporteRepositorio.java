package bo.aportaya.conversaciones.infraestructura.soporte;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · tickets de soporte, por dia de La Paz. Solo cantidades y tiempos: nunca el asunto, un mensaje ni una nota
 * (regla 90.2).
 */
@Repository
public class IndicadoresDeSoporteRepositorio {

    public record Promedio(BigDecimal horas, long casos) {}

    /**
     * El estado al cierre sale del historial, que no se edita: reabrir borra {@code resuelto_en} del ticket. Manda el
     * ultimo acto hasta `al` que mueve el estado: un cambio de estado, o un mensaje de la persona (que reabre).
     */
    private static final String ABIERTOS =
            """
            SELECT count(*) FROM conversaciones.ticket_atencion t
             WHERE (t.abierto_en AT TIME ZONE 'America/La_Paz')::date <= ?
               AND NOT COALESCE((
                   SELECT e.tipo = 'ESTADO' AND e.datos ->> 'a' IN ('RESUELTO', 'CERRADO')
                     FROM conversaciones.evento_ticket e
                    WHERE e.ticket_atencion_id = t.id
                      AND (e.ocurrido_en AT TIME ZONE 'America/La_Paz')::date <= ?
                      AND (e.tipo = 'ESTADO' OR (e.tipo = 'MENSAJE' AND e.actor_id = t.persona_id))
                    ORDER BY e.version DESC
                    LIMIT 1), FALSE)
            """;

    /** Horas de reloj, no de atencion: lo que la persona espero. */
    private static final String TIEMPO =
            """
            SELECT COALESCE(ROUND(AVG(EXTRACT(EPOCH FROM (primera_respuesta_en - abierto_en)) / 3600)::numeric, 2), 0),
                   count(*)
              FROM conversaciones.ticket_atencion
             WHERE (primera_respuesta_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    private static final String PERSONAS_RESPONDIDAS =
            """
            SELECT persona_id FROM conversaciones.ticket_atencion
             WHERE (primera_respuesta_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    public long abiertos(DSLContext dsl, LocalDate al) {
        return dsl.fetchSingle(ABIERTOS, al, al).get(0, Long.class);
    }

    public Promedio primeraRespuesta(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(TIEMPO, desde, hasta);
        return new Promedio(r.get(0, BigDecimal.class), r.get(1, Long.class));
    }

    public PersonasDetras personasRespondidas(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return PersonasDetras.contar(dsl, DSL.resultQuery(PERSONAS_RESPONDIDAS, desde, hasta));
    }
}
