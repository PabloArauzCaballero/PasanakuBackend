-- Precondicion SINTETICA (base desechable): tres alertas de monitoreo abiertas sobre personas sembradas de ejemplo.
INSERT INTO cumplimiento.alerta_monitoreo_lft (regla_monitoreo_id, usuario_id, monto_involucrado, detalle, severidad, estado)
SELECT r.id, u.id, 100.00, '{"origen":"recorrido sintetico"}'::jsonb, 'MEDIA', 'ABIERTA'
  FROM (SELECT id FROM cumplimiento.regla_monitoreo_lft ORDER BY codigo LIMIT 1) r,
       (SELECT id FROM identidad.usuario WHERE codigo_publico IN ('USR000001','USR000002','USR000003')) u;
