-- Condicion 190 · cuantas personas que hoy firman por un negocio tienen un documento que se pueda comparar, y si algun negocio
-- se queda sin quien firme. SOLO LECTURA.
--
-- Uso:   psql -X -v ON_ERROR_STOP=1 -f docs/operacion/quienes-firman-y-su-documento.sql
-- Rol:   el administrador de la base (cruza identidad, kyc y publicidad: ningun servicio puede correrla). La politica de fila se
--        abre con `app.rol = sistema`, solo dentro de esta transaccion.
-- Salida: cantidades por permiso y por rol. Ni identificadores, ni nombres, ni documentos.
--
-- Firman quienes tienen vigente alguno de estos permisos: ENTREGA_EJECUTAR y TESORERIA_OPERAR (retiros), REVERSO_AUTORIZAR
-- (reversos) y BLOQUEO_AUTORIDAD_REGISTRAR / BLOQUEO_AUTORIDAD_LEVANTAR (bloqueos). Si cambia quien firma, se cambia la lista.
\pset pager off
BEGIN TRANSACTION READ ONLY;
SELECT set_config('app.rol', 'sistema', true) \g /dev/null

-- comparables: tienen documento y todos con huella. sin_huella: tienen alguno de antes de las huellas, que se compara recien cuando
-- lo vuelven a cargar. sin_documento: nunca cargaron uno. A estos dos grupos se los compara solo por el nombre.
WITH firman AS (
  SELECT DISTINCT p.codigo AS permiso, r.codigo AS rol, a.usuario_id
    FROM identidad.asignacion_rol a
    JOIN identidad.rol r ON r.id = a.rol_id
    JOIN identidad.rol_permiso rp ON rp.rol_id = r.id
    JOIN identidad.permiso p ON p.id = rp.permiso_id
    JOIN identidad.usuario u ON u.id = a.usuario_id AND u.estado = 'ACTIVO'
   WHERE p.codigo IN ('ENTREGA_EJECUTAR', 'TESORERIA_OPERAR', 'REVERSO_AUTORIZAR',
                      'BLOQUEO_AUTORIDAD_REGISTRAR', 'BLOQUEO_AUTORIDAD_LEVANTAR')
     AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
     AND NOT EXISTS (SELECT 1 FROM identidad.cuenta_servicio s WHERE s.usuario_id = a.usuario_id)
), documentos AS (
  SELECT usuario_id, bool_and(huella_numero IS NOT NULL) AS con_huella FROM kyc.documento_identidad GROUP BY usuario_id
)
SELECT f.permiso, f.rol,
       count(*) AS personas,
       count(*) FILTER (WHERE d.con_huella) AS comparables,
       count(*) FILTER (WHERE NOT d.con_huella) AS sin_huella,
       count(*) FILTER (WHERE d.usuario_id IS NULL) AS sin_documento
  FROM firman f LEFT JOIN documentos d ON d.usuario_id = f.usuario_id
 GROUP BY f.permiso, f.rol
 ORDER BY f.permiso, f.rol;

-- Por permiso, a cuantos negocios les quedan ninguna o una sola persona ajena. Cuenta los vinculos que la base conoce por persona:
-- el portal, el representante legal y los anteriores. A los duenos declarados solo los compara el servicio, asi que el numero real
-- puede ser mayor.
WITH firman AS (
  SELECT DISTINCT p.codigo AS permiso, a.usuario_id
    FROM identidad.asignacion_rol a
    JOIN identidad.rol_permiso rp ON rp.rol_id = a.rol_id
    JOIN identidad.permiso p ON p.id = rp.permiso_id
    JOIN identidad.usuario u ON u.id = a.usuario_id AND u.estado = 'ACTIVO'
   WHERE p.codigo IN ('ENTREGA_EJECUTAR', 'TESORERIA_OPERAR', 'REVERSO_AUTORIZAR',
                      'BLOQUEO_AUTORIDAD_REGISTRAR', 'BLOQUEO_AUTORIDAD_LEVANTAR')
     AND a.revocada_en IS NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > now())
     AND NOT EXISTS (SELECT 1 FROM identidad.cuenta_servicio s WHERE s.usuario_id = a.usuario_id)
), permisos (permiso) AS (
  VALUES ('ENTREGA_EJECUTAR'), ('TESORERIA_OPERAR'), ('REVERSO_AUTORIZAR'),
         ('BLOQUEO_AUTORIDAD_REGISTRAR'), ('BLOQUEO_AUTORIDAD_LEVANTAR')
), partes AS (
  SELECT socio_comercial_id AS socio, usuario_id AS persona FROM publicidad.representante_socio_comercial
   WHERE estado = 'ACTIVO' OR revocado_en IS NULL OR revocado_en > now() - interval '12 months'
  UNION SELECT id, representante_legal_id FROM publicidad.socio_comercial WHERE representante_legal_id IS NOT NULL
  UNION SELECT socio_comercial_id, representante_id FROM publicidad.representante_legal_anterior
), ajenas AS (
  SELECT m.permiso, s.id AS socio, count(f.usuario_id) AS personas
    FROM publicidad.socio_comercial s
    CROSS JOIN permisos m
    LEFT JOIN firman f ON f.permiso = m.permiso
         AND NOT EXISTS (SELECT 1 FROM partes t WHERE t.socio = s.id AND t.persona = f.usuario_id)
   GROUP BY m.permiso, s.id
)
SELECT m.permiso,
       count(a.socio) AS negocios,
       count(a.socio) FILTER (WHERE a.personas = 0) AS sin_nadie_ajeno,
       count(a.socio) FILTER (WHERE a.personas = 1) AS con_una_sola_persona
  FROM permisos m LEFT JOIN ajenas a ON a.permiso = m.permiso
 GROUP BY m.permiso
 ORDER BY m.permiso;
ROLLBACK;
