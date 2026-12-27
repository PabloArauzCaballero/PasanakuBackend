package bo.aportaya.kyc.infraestructura;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** Tableros · la revision de identidades, por dia de La Paz. Solo cantidades (regla 90.2). */
@Repository
public class IndicadoresDeRevisionRepositorio {

    public record Rechazos(long rechazadas, long resueltas) {}

    public record Promedio(BigDecimal horas, long casos) {}

    private static final String RESUELTAS =
            """
            SELECT usuario_id, estado, iniciada_en, resuelta_en
              FROM kyc.verificacion_kyc
             WHERE resuelta_en IS NOT NULL
               AND (resuelta_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    /** Iniciadas hasta `al` que a esa fecha seguian sin decision. */
    public long porRevisar(DSLContext dsl, LocalDate al) {
        return dsl.fetchSingle(
                        """
                        SELECT count(*) FROM kyc.verificacion_kyc
                         WHERE (iniciada_en AT TIME ZONE 'America/La_Paz')::date <= ?
                           AND (CASE WHEN resuelta_en IS NULL THEN estado IN ('PENDIENTE', 'EN_REVISION')
                                     ELSE (resuelta_en AT TIME ZONE 'America/La_Paz')::date > ? END)
                        """,
                        al,
                        al)
                .get(0, Long.class);
    }

    public Promedio tiempoDeRevision(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(
                """
                SELECT COALESCE(ROUND(AVG(EXTRACT(EPOCH FROM (resuelta_en - iniciada_en)) / 3600)::numeric, 2), 0),
                count(*) FROM (%s) r"""
                        .formatted(RESUELTAS),
                desde,
                hasta);
        return new Promedio(r.get(0, BigDecimal.class), r.get(1, Long.class));
    }

    public Rechazos rechazos(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(
                """
                SELECT count(*) FILTER (WHERE estado = 'RECHAZADA'), count(*) FROM (%s) r"""
                        .formatted(RESUELTAS),
                desde,
                hasta);
        return new Rechazos(r.get(0, Long.class), r.get(1, Long.class));
    }

    public PersonasDetras personasResueltas(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                SELECT usuario_id FROM (%s) r""".formatted(RESUELTAS), desde, hasta));
    }

    /** Los dos grupos tienen que ser bastantes: quienes tuvieron un rechazo y quienes no. */
    public PersonasDetras personasDelRechazo(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        PersonasDetras rechazadas = PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                SELECT usuario_id FROM (%s) r WHERE estado = 'RECHAZADA'"""
                                .formatted(RESUELTAS),
                        desde,
                        hasta));
        return PersonasDetras.deTasa(rechazadas, personasResueltas(dsl, desde, hasta));
    }
}
