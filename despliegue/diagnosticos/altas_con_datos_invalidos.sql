-- Cuentas ya creadas con edad, fecha de nacimiento o nombre que hoy no se aceptarian (E17, H2).
-- SOLO LECTURA: transaccion READ ONLY que termina en ROLLBACK. No corrige nada: que hacer con cada una lo decide
-- Cumplimiento. Devuelve cantidades e identificadores internos; nunca nombres, telefonos, correos ni fechas.
--
--   psql "$BD" -X -v ON_ERROR_STOP=1 -f despliegue/diagnosticos/altas_con_datos_invalidos.sql
--
-- La edad se compara restando años a la fecha, no con age(): age() contra '18 years' cuenta como mayor a quien le falta
-- un dia. Nacido un 29 de febrero: cumple el 1 de marzo en los años comunes.
--
-- row_security = off hace FALLAR la consulta si el rol no ve todas las filas, en vez de contar de menos en silencio.
\set ON_ERROR_STOP on
BEGIN TRANSACTION READ ONLY;
SET LOCAL row_security = off;
SET LOCAL statement_timeout = '60s';

\echo '== total por hallazgo y estado de la cuenta'
WITH hoy AS (SELECT (now() AT TIME ZONE 'America/La_Paz')::date AS dia),
hallazgos AS (
  SELECT u.id, u.estado, h.hallazgo
    FROM identidad.usuario u CROSS JOIN hoy
   CROSS JOIN LATERAL (VALUES
     ('FECHA_FUTURA',        u.fecha_nacimiento > hoy.dia),
     ('MENOR_DE_18_HOY',     u.fecha_nacimiento <= hoy.dia AND u.fecha_nacimiento > hoy.dia - interval '18 years'),
     ('MENOR_AL_ABRIRLA',    u.fecha_nacimiento <= hoy.dia - interval '18 years'
                             AND u.fecha_nacimiento > (u.fecha_registro AT TIME ZONE 'America/La_Paz')::date - interval '18 years'),
     ('MAS_DE_120',          u.fecha_nacimiento < hoy.dia - interval '120 years'),
     ('SIN_FECHA',           u.fecha_nacimiento IS NULL AND u.estado NOT IN ('PRE_REGISTRO', 'PENDIENTE_VERIFICACION', 'ELIMINADO')),
     ('NOMBRE_SIN_LETRAS',   u.nombres !~ '[[:alpha:]]'),
     ('APELLIDO_SIN_LETRAS', u.apellidos !~ '[[:alpha:]]')
   ) AS h(hallazgo, hay)
   WHERE h.hay
)
SELECT hallazgo, estado, count(*) AS cuentas FROM hallazgos GROUP BY 1, 2 ORDER BY 1, 2;

\echo '== identificadores internos (hasta 500)'
WITH hoy AS (SELECT (now() AT TIME ZONE 'America/La_Paz')::date AS dia),
hallazgos AS (
  SELECT u.id, u.estado, h.hallazgo
    FROM identidad.usuario u CROSS JOIN hoy
   CROSS JOIN LATERAL (VALUES
     ('FECHA_FUTURA',        u.fecha_nacimiento > hoy.dia),
     ('MENOR_DE_18_HOY',     u.fecha_nacimiento <= hoy.dia AND u.fecha_nacimiento > hoy.dia - interval '18 years'),
     ('MENOR_AL_ABRIRLA',    u.fecha_nacimiento <= hoy.dia - interval '18 years'
                             AND u.fecha_nacimiento > (u.fecha_registro AT TIME ZONE 'America/La_Paz')::date - interval '18 years'),
     ('MAS_DE_120',          u.fecha_nacimiento < hoy.dia - interval '120 years'),
     ('SIN_FECHA',           u.fecha_nacimiento IS NULL AND u.estado NOT IN ('PRE_REGISTRO', 'PENDIENTE_VERIFICACION', 'ELIMINADO')),
     ('NOMBRE_SIN_LETRAS',   u.nombres !~ '[[:alpha:]]'),
     ('APELLIDO_SIN_LETRAS', u.apellidos !~ '[[:alpha:]]')
   ) AS h(hallazgo, hay)
   WHERE h.hay
)
SELECT hallazgo, estado, id AS usuario_id FROM hallazgos ORDER BY 1, 2, 3 LIMIT 500;

ROLLBACK;
