-- Personas activas que pueden administrar accesos o roles y no tienen ficha de personal interno. SOLO LECTURA.
-- Tiene que salir `sin_ficha` 0 (E13 y orquestadora). Muestra cantidades, sin personas. No se carga la fila a mano en la base. (TEST: 6|4 aceptado por el dueno, 30/12)
-- `administradores` tiene que ser mayor que 0: con 0, la consulta no encontro los permisos y no prueba nada.
SET row_security = off;
WITH admin AS (
  SELECT DISTINCT u.id
    FROM identidad.usuario u
    JOIN identidad.asignacion_rol a ON a.usuario_id = u.id AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
    JOIN identidad.rol_permiso rp ON rp.rol_id = a.rol_id AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
    JOIN identidad.permiso p ON p.id = rp.permiso_id AND p.codigo IN ('ACCESOS_ADMINISTRAR', 'USUARIOS_INTERNOS_GESTIONAR', 'ROLES_INTERNOS_GESTIONAR')
   WHERE u.estado = 'ACTIVO'
     AND NOT EXISTS (SELECT 1 FROM identidad.cuenta_servicio c WHERE c.usuario_id = u.id))
SELECT count(*) AS administradores,
       count(*) FILTER (WHERE NOT EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = admin.id)) AS sin_ficha
  FROM admin;
