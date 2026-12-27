package bo.aportaya.cumplimiento.infraestructura;

import java.time.LocalDate;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/**
 * Tableros · cumplimiento: conteos por dia de La Paz. Solo cantidades: ningun dato de persona sale de aca (regla 90.2).
 *
 * <p>Lo que esta «al cierre» se reconstruye con la fecha en que cada cosa se cerro, no con el estado de hoy. La excepcion
 * son las coincidencias en listas, que no guardan cuando aparecieron.
 */
@Repository
public class IndicadoresDeCumplimientoRepositorio {

    /** Cuantos habia que mandar y cuantos salieron a tiempo. */
    public record Cumplidos(long aTiempo, long vencian) {}

    public long alertasAbiertas(DSLContext dsl, LocalDate al) {
        return contar(
                dsl,
                """
                SELECT count(*) FROM cumplimiento.alerta_monitoreo_lft
                 WHERE (detectada_en AT TIME ZONE 'America/La_Paz')::date <= ?
                   AND (CASE WHEN cerrada_en IS NULL THEN estado IN ('ABIERTA', 'EN_ANALISIS')
                             ELSE (cerrada_en AT TIME ZONE 'America/La_Paz')::date > ? END)
                """,
                al,
                al);
    }

    public long casosFueraDePlazo(DSLContext dsl, LocalDate al) {
        return contar(
                dsl,
                """
                SELECT count(*) FROM cumplimiento.caso_investigacion_lft
                 WHERE (abierto_en AT TIME ZONE 'America/La_Paz')::date <= ?
                   AND (plazo_limite AT TIME ZONE 'America/La_Paz')::date <= ?
                   AND (CASE WHEN cerrado_en IS NULL THEN estado <> 'CERRADO'
                             ELSE (cerrado_en AT TIME ZONE 'America/La_Paz')::date > ? END)
                """,
                al,
                al,
                al);
    }

    /** Foto de hoy: {@code coincidencia_lista} no dice cuando aparecio, asi que no hay como mirar hacia atras. */
    public long coincidenciasPendientes(DSLContext dsl) {
        return contar(dsl, "SELECT count(*) FROM cumplimiento.coincidencia_lista WHERE estado = 'PENDIENTE'");
    }

    /**
     * De los reportes cuya fecha limite cae en el rango, cuantos se enviaron hasta esa fecha. El reporte de operacion
     * sospechosa (ROS) es reservado y no entra, ni como cantidad.
     */
    public Cumplidos reportes(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        Record r = dsl.fetchSingle(
                """
                SELECT count(*) FILTER (WHERE EXISTS (
                           SELECT 1 FROM cumplimiento.envio_regulatorio e
                            WHERE e.reporte_regulatorio_id = r.id AND e.estado IN ('ENVIADO', 'ACEPTADO')
                              AND (e.fecha_envio AT TIME ZONE 'America/La_Paz')::date <= r.fecha_limite)),
                       count(*)
                  FROM cumplimiento.reporte_regulatorio r
                  JOIN cumplimiento.catalogo_reporte_regulatorio c ON c.id = r.catalogo_reporte_id
                 WHERE c.codigo <> 'ROS' AND r.fecha_limite BETWEEN ? AND ?
                """,
                desde,
                hasta);
        return new Cumplidos(r.get(0, Long.class), r.get(1, Long.class));
    }

    public long capacitacionesAprobadas(DSLContext dsl, LocalDate desde, LocalDate hasta) {
        return contar(
                dsl,
                "SELECT count(*) FROM cumplimiento.capacitacion_cumplimiento WHERE aprobada AND fecha BETWEEN ? AND ?",
                desde,
                hasta);
    }

    private static long contar(DSLContext dsl, String sql, Object... valores) {
        return dsl.fetchSingle(sql, valores).get(0, Long.class);
    }
}
