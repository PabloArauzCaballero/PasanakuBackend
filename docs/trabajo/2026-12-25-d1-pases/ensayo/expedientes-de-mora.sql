WITH e AS (
  SELECT r.id, r.fecha_limite_subsanacion AS limite, d.estado AS descargo, d.resuelto_en, a.estado AS apelacion,
         coalesce((SELECT h.estado_nuevo FROM garantia.historial_estado_incumplimiento h WHERE h.registro_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1), r.estado) AS estado
    FROM garantia.registro_incumplimiento r
    LEFT JOIN LATERAL (SELECT estado, resuelto_en FROM garantia.descargo_participante WHERE registro_id = r.id ORDER BY presentado_en DESC LIMIT 1) d ON true
    LEFT JOIN LATERAL (SELECT x.estado FROM garantia.apelacion_sancion x JOIN garantia.sancion s ON s.id = x.sancion_id WHERE s.registro_id = r.id ORDER BY x.presentada_en DESC LIMIT 1) a ON true
), f AS (
  SELECT id, CASE
      WHEN estado IN ('SUBSANADO','CASTIGADO_INCOBRABLE','ANULADO_POR_ERROR','PRESCRITO') OR apelacion = 'ACEPTADA' THEN 'cerrado'
      WHEN apelacion = 'RECHAZADA' THEN 'FIRME'
      WHEN apelacion IN ('PRESENTADA','ADMITIDA','EN_REVISION') THEN 'abierto'
      WHEN descargo IS NULL THEN CASE WHEN now() > limite THEN 'FIRME' ELSE 'abierto' END
      WHEN descargo = 'ACEPTADO' THEN 'cerrado'
      WHEN descargo = 'RECHAZADO' THEN CASE WHEN now() > resuelto_en + interval '5 days' THEN 'FIRME' ELSE 'abierto' END
      ELSE 'abierto' END AS situacion
    FROM e)
SELECT situacion, count(*), CASE WHEN situacion = 'FIRME' THEN string_agg(id::text, ' ' ORDER BY id) END AS expedientes FROM f GROUP BY 1 ORDER BY 1;
