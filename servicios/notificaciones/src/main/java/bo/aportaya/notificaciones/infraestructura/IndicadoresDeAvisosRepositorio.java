package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/**
 * Tableros · los avisos que no llegaron. Se cuentan los envios por el dia (La Paz) en que se encolaron: uno fallido puede
 * no tener fecha de envio. Los que siguen PENDIENTE todavia no son ni una cosa ni la otra.
 */
@Repository
public class IndicadoresDeAvisosRepositorio {

    public record Envios(long fallidos, long enviados) {}

    private static final String FALLIDOS = "('FALLIDO', 'RECHAZADO', 'EXPIRADO')";

    private static final String RESUELTOS =
            """
            SELECT e.estado, n.usuario_id
              FROM notificaciones.envio_notificacion e
              JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
             WHERE e.estado <> 'PENDIENTE'
               AND (e.encolado_en AT TIME ZONE 'America/La_Paz')::date BETWEEN ? AND ?
            """;

    public Envios envios(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(
                """
                SELECT count(*) FILTER (WHERE estado IN %s), count(*) FROM (%s) e"""
                        .formatted(FALLIDOS, RESUELTOS),
                desde,
                hasta);
        return new Envios(r.get(0, Long.class), r.get(1, Long.class));
    }

    /** Los dos grupos tienen que ser bastantes: a quienes no les llego alguno y a quienes si. */
    public PersonasDetras personas(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        PersonasDetras todas = PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                SELECT usuario_id FROM (%s) e""".formatted(RESUELTOS), desde, hasta));
        PersonasDetras sinAviso = PersonasDetras.contar(
                dsl,
                DSL.resultQuery(
                        """
                SELECT usuario_id FROM (%s) e WHERE estado IN %s"""
                                .formatted(RESUELTOS, FALLIDOS),
                        desde,
                        hasta));
        return PersonasDetras.deTasa(sinAviso, todas);
    }
}
