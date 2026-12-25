SET row_security = off;
WITH p AS (
  SELECT u.id, u.codigo_publico, coalesce(btrim(u.correo), '') = '' AS sin_correo,
         EXISTS (SELECT 1 FROM identidad.usuario_interno i WHERE i.usuario_id = u.id) AS interno,
         EXISTS (SELECT 1 FROM identidad.token_verificacion t WHERE t.usuario_id = u.id AND t.proposito = 'VERIFICACION_CORREO' AND t.estado = 'CONSUMIDO') AS confirmo,
         EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.confirmado_en IS NOT NULL) AS tuvo,
         EXISTS (SELECT 1 FROM identidad.factor_mfa f WHERE f.usuario_id = u.id AND f.tipo = 'TOTP' AND f.activo AND f.confirmado_en IS NOT NULL
                    AND f.secreto_cifrado NOT LIKE 'enc:v1:sintetico-%') AS tiene
    FROM identidad.usuario u
   WHERE u.estado = 'ACTIVO' AND EXISTS (SELECT 1 FROM identidad.asignacion_rol a JOIN identidad.rol r ON r.id = a.rol_id
           WHERE a.usuario_id = u.id AND a.ambito = 'GLOBAL' AND a.revocada_en IS NULL AND r.codigo NOT IN ('PARTICIPANTE', 'ORGANIZADOR') AND r.codigo NOT LIKE 'SERVICIO_%'))
SELECT codigo_publico, CASE WHEN tuvo THEN 'tuvo autenticador y hoy no sirve: no puede activar otro sin ayuda' WHEN sin_correo THEN 'no tiene correo'
         ELSE 'nadie comprobo su correo' END AS motivo
  FROM p WHERE NOT tiene AND (tuvo OR sin_correo OR NOT (interno OR confirmo)) ORDER BY 1;
