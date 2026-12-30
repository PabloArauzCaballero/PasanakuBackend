-- R-SEG-09 · quien tiene HOY juntos dos permisos que el catalogo declara incompatibles. Solo lee: informa, no quita nada.
-- Se corre despues de sembrar pares nuevos, porque la base frena asignaciones nuevas pero no revisa las que ya estaban.
-- Uso: psql -d <base> -f docs/operacion/permisos-incompatibles-juntos.sql   (devuelve identificadores, sin datos personales)
WITH vigentes AS (
  SELECT DISTINCT a.usuario_id, rp.permiso_id, r.codigo AS rol
    FROM identidad.asignacion_rol a
    JOIN identidad.rol r ON r.id = a.rol_id
    JOIN identidad.rol_permiso rp ON rp.rol_id = a.rol_id
   WHERE a.revocada_en IS NULL
     AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
     AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
)
SELECT x.usuario_id,
       pa.codigo AS permiso_a, string_agg(DISTINCT x.rol, ', ') AS por_los_cargos_a,
       pb.codigo AS permiso_b, string_agg(DISTINCT y.rol, ', ') AS por_los_cargos_b,
       i.motivo, i.admite_excepcion
  FROM identidad.par_incompatible i
  JOIN identidad.permiso pa ON pa.id = i.permiso_a_id
  JOIN identidad.permiso pb ON pb.id = i.permiso_b_id
  JOIN vigentes x ON x.permiso_id = i.permiso_a_id
  JOIN vigentes y ON y.permiso_id = i.permiso_b_id AND y.usuario_id = x.usuario_id
 GROUP BY x.usuario_id, pa.codigo, pb.codigo, i.motivo, i.admite_excepcion
 ORDER BY pa.codigo, pb.codigo, x.usuario_id;
