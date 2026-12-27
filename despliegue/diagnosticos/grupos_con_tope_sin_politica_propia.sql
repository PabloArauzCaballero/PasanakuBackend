-- R-GRP-24 · grupos en marcha que fijaron un tope de recargo y no tienen en aportes su politica con ese tope. Tiene que volver vacia. Solo
-- lee: aca no se repara nada. Pasa si un grupo arranca con `grupos` nuevo y `aportes` viejo: el aviso de inicio ya se leyo sin el
-- tope y no vuelve a llegar. Ese grupo queda con el tope general, que puede cobrarle mas de lo que dice su reglamento.
--
--   psql -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/grupos_con_tope_sin_politica_propia.sql
--
-- Correrla con la conexion del dueño, despues de publicar `grupos` y otra vez a los pocos minutos: entre que un grupo arranca y aportes
-- lee el aviso puede aparecer un momento. `cuotas_con_recargo`: cuotas de ese grupo que ya tienen un recargo cargado.
SELECT g.id AS grupo_id, g.estado, g.moneda, g.tope_recargo_mora AS tope_del_grupo, p.tope_recargo AS tope_en_aportes,
       (SELECT count(*) FROM aportes.obligacion_aporte o WHERE o.grupo_id = g.id AND o.tipo = 'RECARGO_MORA') AS cuotas_con_recargo
  FROM grupos.grupo g
  LEFT JOIN aportes.politica_mora p ON p.grupo_id = g.id
 WHERE g.tope_recargo_mora IS NOT NULL
   AND g.estado IN ('CONFORMADO', 'ACTIVO', 'EN_CURSO')
   AND p.tope_recargo IS DISTINCT FROM g.tope_recargo_mora
 ORDER BY g.id;
