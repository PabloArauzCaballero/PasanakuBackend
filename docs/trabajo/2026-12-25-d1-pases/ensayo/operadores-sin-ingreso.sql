SET row_security = off;
WITH p AS (
  SELECT u.id, u.codigo_publico, u.estado, coalesce(btrim(u.correo), '') = '' AS sin_correo,
         EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = u.id AND a.revocada_en IS NULL
                    AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND r.codigo = 'SUPER_ADMIN') AS super,
         EXISTS (SELECT 1 FROM identidad.credencial_acceso c WHERE c.usuario_id = u.id) AS clave,
         EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id) AS interno,
         EXISTS (SELECT 1 FROM identidad.token_verificacion t WHERE t.usuario_id = u.id AND t.estado = 'CONSUMIDO' AND t.proposito IN
                    ('VERIFICACION_CORREO', 'INVITACION_OPERADOR', 'RECUPERACION_OPERADOR_CLAVE', 'REINSCRIPCION_FACTOR')) AS confirmo,
         EXISTS (SELECT 1 FROM identidad.solicitud_recuperacion_acceso s WHERE s.usuario_id = u.id AND s.alcance = 'CLAVE'
                    AND (s.estado IN ('APROBADA', 'EMITIDA') OR s.estado = 'COMPLETADA' AND s.completada_en > now() - interval '72 hours')) AS espera,
         EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.confirmado_en IS NOT NULL) AS tuvo,
         EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo AND f.confirmado_en IS NOT NULL
                    AND f.secreto_cifrado NOT LIKE 'enc:v1:sintetico-%') AS tiene
    FROM identidad.usuario u
   WHERE u.estado NOT IN ('ELIMINADO', 'BAJA_LABORAL', 'BAJA_VOLUNTARIA')
     AND EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id WHERE a.usuario_id = u.id AND a.ambito = 'GLOBAL' AND a.revocada_en IS NULL
           AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now()) AND r.codigo NOT IN ('PARTICIPANTE', 'ORGANIZADOR', 'ANUNCIANTE') AND r.codigo NOT LIKE 'SERVICIO_%')
), m AS (
  SELECT codigo_publico, super, CASE
      WHEN estado IN ('SUSPENDIDO', 'BLOQUEADO_SEGURIDAD') THEN 'MIRAR: la cuenta esta ' || estado || '; confirmar que es a proposito'
      WHEN NOT clave THEN 'MIRAR: no acepto la invitacion; mandarle otra'
      WHEN super AND NOT confirmo THEN 'FRENA: SUPER_ADMIN siempre recibe un codigo por correo, y nadie comprobo el suyo'
      WHEN tiene THEN NULL
      WHEN tuvo THEN 'FRENA: tuvo autenticador y hoy no sirve; no puede activar otro sin ayuda'
      WHEN sin_correo THEN 'FRENA: no tiene correo'
      WHEN NOT (interno OR confirmo) THEN 'FRENA: nadie comprobo su correo'
      WHEN espera THEN 'FRENA: recupero la clave hace poco; puede activar el autenticador a las 72 horas o al cerrarse el pedido' END AS que
    FROM p)
SELECT codigo_publico, super AS super_admin, que FROM m WHERE que IS NOT NULL ORDER BY que, codigo_publico;
