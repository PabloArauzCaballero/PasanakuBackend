package bo.aportaya.garantia.infraestructura;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Result;
import org.springframework.stereotype.Component;

/**
 * Los expedientes abiertos a los que les falta la constancia de un aviso (R-GAR-21): el de la apertura si nadie respondio,
 * o el del rechazo si el descargo se rechazo y no se apelo. Sin ella el plazo no corre y no quedan firmes.
 *
 * <p>Se vuelve a avisar solo a los que estaban en plazo con la cuenta anterior. A una persona se le muestran todos los que
 * ya cumplieron un dia habil sin aviso. A quien tiene el plazo frenado (R-GAR-22) no se le vuelve a
 * avisar todavia, pero se lista enseguida, con desde cuando, por que y cuantas veces: nadie frena su plazo sin que se vea.
 * Tampoco se le avisa a quien falta confirmarle que debe (R-GAR-24): si pasa un dia asi, se lista.
 */
@Component
public class ExpedientesSinConstancia {

    private static final UUID NINGUNO = new UUID(0, 0);

    /** Una sola consulta para los dos usos: {@code todos} trae tambien los vencidos con la cuenta anterior. */
    private Result<Record> leer(
            DSLContext dsl,
            boolean todos,
            int diasDeApelacion,
            OffsetDateTime ahora,
            OffsetDateTime abiertosAntesDe,
            UUID despuesDe,
            int limite,
            int desplazamiento) {
        return dsl.fetch(
                """
                WITH faltantes AS (
                  SELECT r.id, r.usuario_id, r.codigo_expediente,
                         CASE WHEN ap.por_avisar THEN 'APELACION_RESUELTA' WHEN d.id IS NULL THEN 'DESCARGO_HABILITADO'
                              ELSE 'DESCARGO_RESUELTO' END AS tipo,
                         fr.frenado_desde, fr.frenado_por, fr.frenos,
                         GREATEST(CASE WHEN ap.por_avisar THEN ap.resuelta_en END, COALESCE(d.resuelto_en, r.notificado_en, r.detectado_en), fr.volvio) AS desde,
                         CASE WHEN ap.por_avisar THEN ap.resuelta_en WHEN d.id IS NULL THEN COALESCE(r.fecha_limite_subsanacion, r.detectado_en)
                              ELSE COALESCE(d.resuelto_en, d.presentado_en) + make_interval(days => ?) END AS vencia
                    FROM garantia.registro_incumplimiento r
                    LEFT JOIN garantia.descargo_participante d ON d.registro_id = r.id
                    LEFT JOIN LATERAL (
                      SELECT h.estado_nuevo FROM garantia.historial_estado_incumplimiento h
                       WHERE h.registro_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1) h ON true
                    LEFT JOIN LATERAL (
                      SELECT max(f.desde) FILTER (WHERE f.hasta = 'infinity') AS frenado_desde,
                             max(f.porque) FILTER (WHERE f.hasta = 'infinity') AS frenado_por,
                             max(f.hasta) FILTER (WHERE f.hasta < 'infinity') AS volvio,
                             count(*) FILTER (WHERE f.hasta > r.detectado_en) AS frenos
                        FROM garantia.fn_gar_frenos(r.id) f) fr ON true
                    LEFT JOIN LATERAL (
                      SELECT a.resuelta_en, garantia.fn_gar_rechazo_por_avisar(r.id) AS por_avisar
                        FROM garantia.sancion s JOIN garantia.apelacion_sancion a ON a.sancion_id = s.id
                       WHERE s.registro_id = r.id ORDER BY a.presentada_en DESC LIMIT 1) ap ON true
                   WHERE COALESCE(h.estado_nuevo, r.estado)
                           NOT IN ('SUBSANADO', 'CASTIGADO_INCOBRABLE', 'ANULADO_POR_ERROR', 'PRESCRITO')
                     AND (d.id IS NULL OR d.estado = 'RECHAZADO')
                     AND (?::boolean OR NOT garantia.fn_gar_sin_confirmar(r.id))
                     AND COALESCE(ap.por_avisar, NOT EXISTS (
                           SELECT 1 FROM garantia.constancia_aviso_expediente c
                            WHERE c.registro_id = r.id
                              AND c.tipo = CASE WHEN d.id IS NULL THEN 'DESCARGO_HABILITADO' ELSE 'DESCARGO_RESUELTO' END
                              AND garantia.fn_gar_constancia_vale(c.registro_id, c.guardado_en, c.limite))))
                SELECT f.*, count(*) OVER () AS total,
                       EXISTS (SELECT 1 FROM garantia.lista_restriccion_interna l
                                WHERE l.registro_origen_id = f.id AND l.retirado_en IS NULL
                                  AND (l.vigente_hasta IS NULL OR l.vigente_hasta > ?::timestamptz)) AS restringida
                  FROM faltantes f
                 WHERE (?::boolean OR ((f.vencia >= ?::timestamptz OR f.tipo = 'APELACION_RESUELTA') AND f.frenado_desde IS NULL))
                   AND (f.desde < ?::timestamptz OR f.frenado_desde IS NOT NULL)
                   AND f.id > ?::uuid
                 ORDER BY CASE WHEN ?::boolean THEN f.desde END, f.id
                 LIMIT ? OFFSET ?
                """,
                diasDeApelacion,
                todos,
                ahora,
                todos,
                ahora,
                abiertosAntesDe,
                despuesDe,
                todos,
                limite,
                desplazamiento);
    }

    /** Los que todavia estaban en plazo y se avisaron antes de {@code avisadosAntesDe}, de a tandas por id. */
    public List<UUID> porAvisarDeNuevo(
            DSLContext dsl,
            int diasDeApelacion,
            OffsetDateTime ahora,
            OffsetDateTime avisadosAntesDe,
            UUID despuesDe,
            int tanda) {
        return leer(dsl, false, diasDeApelacion, ahora, avisadosAntesDe, despuesDe, tanda, 0)
                .getValues("id", UUID.class);
    }

    /** Los que ya cumplieron un dia habil sin que conste el aviso, del mas antiguo al mas nuevo. */
    public List<SinAviso> paraRevisar(
            DSLContext dsl,
            int diasDeApelacion,
            OffsetDateTime ahora,
            OffsetDateTime abiertosAntesDe,
            int limite,
            int desplazamiento) {
        return leer(dsl, true, diasDeApelacion, ahora, abiertosAntesDe, NINGUNO, limite, desplazamiento)
                .map(f -> new SinAviso(
                        f.get("id", UUID.class),
                        f.get("usuario_id", UUID.class),
                        f.get("codigo_expediente", String.class),
                        f.get("tipo", String.class),
                        f.get("desde", OffsetDateTime.class),
                        f.get("vencia", OffsetDateTime.class),
                        f.get("restringida", Boolean.class),
                        Optional.ofNullable(f.get("frenado_desde", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("frenado_por", String.class)),
                        f.get("frenos", Integer.class)));
    }

    public long contarParaRevisar(
            DSLContext dsl, int diasDeApelacion, OffsetDateTime ahora, OffsetDateTime abiertosAntesDe) {
        return leer(dsl, true, diasDeApelacion, ahora, abiertosAntesDe, NINGUNO, 1, 0)
                .getValues("total", Long.class)
                .stream()
                .findFirst()
                .orElse(0L);
    }

    public record SinAviso(
            UUID expedienteId,
            UUID usuarioId,
            String codigoExpediente,
            String avisoQueFalta,
            OffsetDateTime desde,
            OffsetDateTime vencia,
            boolean restringida,
            Optional<OffsetDateTime> frenadoDesde,
            Optional<String> frenadoPor,
            int vecesFrenado) {}
}
