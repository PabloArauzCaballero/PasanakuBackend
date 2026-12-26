-- Personas que hoy pueden revisar documentos de un negocio Y administrar anunciantes. SOLO LECTURA. Muestra identificadores, sin nombres.
-- Origen: E7, por mensaje. Le sumé que cuente solo lo vigente. Despues de TEST: antes de sembrar ese par como incompatible, y con los
-- permisos de la 116 ya sembrados. `permisos_que_existen` tiene que dar 2: con menos, la respuesta vacia no prueba nada.
SET row_security = off;
SELECT count(*) AS permisos_que_existen FROM identidad.permiso WHERE codigo IN ('DOCUMENTO_DE_SOCIO_REVISAR', 'PUBLICIDAD_ANUNCIANTES');
SELECT a.usuario_id, array_agg(DISTINCT r.codigo) AS roles
  FROM identidad.asignacion_rol a
  JOIN identidad.rol r ON r.id = a.rol_id
  JOIN identidad.rol_permiso rp ON rp.rol_id = a.rol_id AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
  JOIN identidad.permiso p ON p.id = rp.permiso_id
 WHERE p.codigo IN ('DOCUMENTO_DE_SOCIO_REVISAR', 'PUBLICIDAD_ANUNCIANTES')
   AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
 GROUP BY a.usuario_id HAVING count(DISTINCT p.codigo) = 2 ORDER BY 1;
