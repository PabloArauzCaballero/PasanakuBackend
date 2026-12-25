-- Quien reune hoy permisos incompatibles (R-SEG-21 y R-SEG-32). Solo lectura: no revoca ni cambia nada.
-- Se corre ANTES de aplicar el esquema que trae R-SEG-21, y de nuevo despues. No muestra nombres ni contactos.
--   psql -X -v ON_ERROR_STOP=1 -f personas_con_permisos_incompatibles.sql
--
-- El esquema se aplica igual aunque haya filas: el control mira asignaciones nuevas, no las que ya estan. Cada fila se
-- corrige revocando UNO de los dos roles desde el backoffice, con su motivo.
-- S5 mira al auditor por su rol y no por los pares, que los trae la semilla: asi se lo ve ANTES del primer pase con R-SEG-32.
-- Si S3 da 1 o 0, no se le revoca a esa persona el rol con ACCESOS_ADMINISTRAR hasta que haya otra.

BEGIN TRANSACTION READ ONLY;
SET LOCAL app.rol = 'sistema';

\echo 'S1 · personas que reunen un par incompatible'
WITH vivos AS (
  SELECT ar.usuario_id, r.codigo AS rol, rp.permiso_id
    FROM identidad.asignacion_rol ar
    JOIN identidad.rol r ON r.id = ar.rol_id
    JOIN identidad.rol_permiso rp ON rp.rol_id = r.id
   WHERE ar.revocada_en IS NULL
     AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
     AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
)
SELECT a.usuario_id, pa.codigo AS permiso_uno, a.rol AS por_el_rol, pb.codigo AS permiso_otro, b.rol AS por_el_otro_rol
  FROM identidad.par_incompatible pi
  JOIN identidad.permiso pa ON pa.id = pi.permiso_a_id
  JOIN identidad.permiso pb ON pb.id = pi.permiso_b_id
  JOIN vivos a ON a.permiso_id = pi.permiso_a_id
  JOIN vivos b ON b.permiso_id = pi.permiso_b_id AND b.usuario_id = a.usuario_id
 ORDER BY 1, 2, 3, 4, 5;

\echo 'S2 · roles que reunen un par por si solos'
SELECT r.codigo AS rol, pa.codigo AS permiso_uno, pb.codigo AS permiso_otro
  FROM identidad.par_incompatible pi
  JOIN identidad.permiso pa ON pa.id = pi.permiso_a_id
  JOIN identidad.permiso pb ON pb.id = pi.permiso_b_id
  JOIN identidad.rol_permiso ra ON ra.permiso_id = pi.permiso_a_id AND (ra.vigente_hasta IS NULL OR ra.vigente_hasta > now())
  JOIN identidad.rol_permiso rb ON rb.permiso_id = pi.permiso_b_id AND rb.rol_id = ra.rol_id
                               AND (rb.vigente_hasta IS NULL OR rb.vigente_hasta > now())
  JOIN identidad.rol r ON r.id = ra.rol_id
 ORDER BY 1, 2, 3;

\echo 'S3 · personas activas que administran accesos'
SELECT count(DISTINCT ar.usuario_id) AS administradores_de_accesos
  FROM identidad.asignacion_rol ar
  JOIN identidad.usuario u ON u.id = ar.usuario_id AND u.estado = 'ACTIVO'
  JOIN identidad.rol_permiso rp ON rp.rol_id = ar.rol_id AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
  JOIN identidad.permiso p ON p.id = rp.permiso_id AND p.codigo = 'ACCESOS_ADMINISTRAR'
 WHERE ar.revocada_en IS NULL
   AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now());

\echo 'S4 · el dueño del esquema ve todas las filas (tiene que decir t; correr con el MISMO usuario que aplica el esquema)'
SELECT rolsuper OR rolbypassrls AS ve_todas_las_filas FROM pg_roles WHERE rolname = current_user;

\echo 'S5 · personas que auditan y ademas operan, aprueban o administran (R-SEG-32). Resolver antes de aplicar'
SELECT ar.usuario_id, r.codigo AS rol_que_opera, count(*) AS permisos_que_operan,
       'revocar este rol o el de auditor, desde Personal y accesos y con motivo' AS que_hacer
  FROM identidad.asignacion_rol ar
  JOIN identidad.rol r ON r.id = ar.rol_id
  JOIN identidad.rol_permiso rp ON rp.rol_id = r.id AND (rp.vigente_hasta IS NULL OR rp.vigente_hasta > now())
  JOIN identidad.permiso p ON p.id = rp.permiso_id
 WHERE ar.revocada_en IS NULL
   AND (ar.vigente_hasta IS NULL OR ar.vigente_hasta > now())
   -- La misma lista que la semilla y que prueba_humo.sql: cambian juntas.
   AND p.codigo <> 'AUDITORIA_INTERNA_EJERCER'
   AND p.accion NOT IN ('ACCEDER', 'COMPARTIR', 'EXPORTAR', 'LEER', 'LEER_TERCEROS', 'VER')
   AND p.accion NOT LIKE 'VER\_%'
   AND p.codigo NOT IN ('BILLETERA_OPERAR', 'GRUPO_ADMINISTRAR', 'GRUPO_CREAR', 'INVERSION_OPERAR', 'PORTAL_SOCIO',
                        'PUBLICIDAD_CAMPANA_GESTIONAR')
   AND EXISTS (SELECT 1
                 FROM identidad.asignacion_rol au
                 JOIN identidad.rol ra ON ra.id = au.rol_id AND ra.codigo IN ('AUDITOR_INTERNO', 'AUDITOR_READONLY')
                WHERE au.usuario_id = ar.usuario_id
                  AND au.revocada_en IS NULL
                  AND (au.vigente_hasta IS NULL OR au.vigente_hasta > now()))
 GROUP BY ar.usuario_id, r.codigo
 ORDER BY 1, 2;

ROLLBACK;
