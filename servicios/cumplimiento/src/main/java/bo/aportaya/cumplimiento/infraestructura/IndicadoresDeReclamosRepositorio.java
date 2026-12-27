package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · reclamos, por dia de La Paz. El plazo que vale es el prorrogado si hubo prorroga. Nunca se lee el texto del
 * reclamo ni el de la respuesta.
 */
@Repository
public class IndicadoresDeReclamosRepositorio {

    public record Cumplidos(long aTiempo, long vencian) {}

    public record Promedio(BigDecimal dias, long casos) {}

    /** Los que vencian en el rango; los parametros son desde y hasta. */
    private static final String VENCIAN =
            """
            SELECT usuario_id, fecha_respuesta, COALESCE(plazo_prorrogado_hasta, plazo_respuesta) AS limite
              FROM cumplimiento.reclamo_cliente
             WHERE (COALESCE(plazo_prorrogado_hasta, plazo_respuesta) AT TIME ZONE 'America/La_Paz')::date
                   BETWEEN ? AND ?
            """;

    // Se arman una sola vez y solo con constantes: nada de afuera entra al texto de la consulta.
    private static final String EN_PLAZO =
            """
            SELECT count(*) FILTER (WHERE fecha_respuesta <= limite), count(*) FROM (%s) v
            """
                    .formatted(VENCIAN);

    private static final String PERSONAS =
            """
            SELECT usuario_id FROM (%s) v
            """.formatted(VENCIAN);

    private static final String PERSONAS_FUERA =
            """
            SELECT usuario_id FROM (%s) v WHERE fecha_respuesta IS NULL OR fecha_respuesta > limite
            """
                    .formatted(VENCIAN);

    public long ingresados(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*) FROM cumplimiento.reclamo_cliente
                         WHERE (fecha_ingreso AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta)
                .get(0, Long.class);
    }

    public long abiertos(DSLContext dsl, LocalDate al) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*) FROM cumplimiento.reclamo_cliente
                         WHERE (fecha_ingreso AT TIME ZONE 'America/La_Paz')::date <= ?
                           AND (fecha_respuesta IS NULL
                                OR (fecha_respuesta AT TIME ZONE 'America/La_Paz')::date > ?)
                        """,
                        al,
                        al)
                .get(0, Long.class);
    }

    public Cumplidos enPlazo(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(EN_PLAZO, desde, hasta);
        return new Cumplidos(r.get(0, Long.class), r.get(1, Long.class));
    }

    /** Los dos grupos tienen que ser bastantes: quienes tuvieron alguno fuera de plazo y quienes no. */
    public PersonasDetras personasDelPlazo(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        PersonasDetras todas = PersonasDetras.contar(dsl, DSL.resultQuery(PERSONAS, desde, hasta));
        PersonasDetras fuera = PersonasDetras.contar(dsl, DSL.resultQuery(PERSONAS_FUERA, desde, hasta));
        return PersonasDetras.deTasa(fuera, todas);
    }

    /** Dias corridos entre el ingreso y la respuesta, de los respondidos en el rango. Dos decimales. */
    public Promedio tiempoDeRespuesta(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(
                """
                SELECT COALESCE(ROUND(AVG((fecha_respuesta AT TIME ZONE 'America/La_Paz')::date
                                          - (fecha_ingreso AT TIME ZONE 'America/La_Paz')::date), 2), 0),
                       count(*)
                  FROM cumplimiento.reclamo_cliente
                 WHERE (fecha_respuesta AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                """,
                desde,
                hasta);
        return new Promedio(r.get(0, BigDecimal.class), r.get(1, Long.class));
    }

    public PersonasDetras personasRespondidas(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                        SELECT usuario_id FROM cumplimiento.reclamo_cliente
                         WHERE (fecha_respuesta AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
                        """,
                        desde,
                        hasta));
    }
}
